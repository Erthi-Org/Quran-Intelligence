import csv
import json
import sys
from pathlib import Path
from urllib.request import Request, urlopen


def main(inventory: Path, report: Path) -> int:
    with inventory.open(encoding="utf-8", newline="") as stream:
        coordinates = sorted({
            (f"{row['group']}:{row['module']}", row["version"])
            for row in csv.DictReader(stream, delimiter="\t")
        })
    if not coordinates:
        raise ValueError("The runtime inventory contains no Maven modules")

    queries = [{"package": {"ecosystem": "Maven", "name": name}, "version": version}
               for name, version in coordinates]
    request = Request(
        "https://api.osv.dev/v1/querybatch",
        data=json.dumps({"queries": queries}).encode("utf-8"),
        headers={"Content-Type": "application/json"},
    )
    with urlopen(request, timeout=30) as response:
        results = json.load(response)["results"]
    findings = []
    for (name, version), result in zip(coordinates, results, strict=True):
        vulnerabilities = [item["id"] for item in result.get("vulns", [])]
        if vulnerabilities or result.get("next_page_token"):
            findings.append({"module": name, "version": version, "ids": vulnerabilities,
                             "more_results": bool(result.get("next_page_token"))})
    evidence = {"ecosystem": "Maven", "scope": "debug and release runtime",
                "coordinates_checked": len(coordinates), "findings": findings}
    report.write_text(json.dumps(evidence, indent=2) + "\n", encoding="utf-8")
    return int(bool(findings))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(f"Usage: {sys.argv[0]} RUNTIME_INVENTORY.tsv REPORT.json")
    sys.exit(main(Path(sys.argv[1]), Path(sys.argv[2])))
