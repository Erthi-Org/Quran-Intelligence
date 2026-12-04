"""WSGI API and single SMTP worker for the Erthi support queue."""
import hashlib
import ipaddress
import json
import os
import re
import smtplib
import sqlite3
import ssl
import time
import uuid
from email.message import EmailMessage
from contextlib import contextmanager, closing

MAX_BODY = 16384
MAX_HOURLY = 5
KINDS = {"idea", "complaint", "question", "bug"}
EMAIL = re.compile(r"[^\s@,;<>]{1,64}@[A-Za-z0-9.-]+\.[A-Za-z]{2,63}")


@contextmanager
def database(path):
    with closing(sqlite3.connect(path, timeout=10)) as db, db:
        db.execute("""create table if not exists messages (
            id text primary key, ip text, time integer, digest text,
            body text, sent integer default 0)""")
        yield db


def validate(value):
    limits = {"name": 100, "email": 254, "kind": 20, "subject": 140, "message": 3000}
    if not isinstance(value, dict) or value.keys() != limits.keys():
        raise ValueError("invalid fields")
    if any(not isinstance(value[k], str) or len(value[k]) > limit for k, limit in limits.items()):
        raise ValueError("invalid field length")
    clean = {k: v.strip() for k, v in value.items()}
    if not EMAIL.fullmatch(clean["email"]) or clean["kind"] not in KINDS or not all(
            clean[key] for key in ("subject", "message")):
        raise ValueError("invalid fields")
    if any(ord(c) < 32 for k in ("subject", "name", "email") for c in clean[k]):
        raise ValueError("invalid header characters")
    return clean


def make_app(path, rate_secret):
    if len(rate_secret) < 32:
        raise ValueError("a server-only rate-limit key is required")

    def app(env, respond):
        def reply(status):
            respond(status, [("Content-Type", "application/json"), ("Cache-Control", "no-store")])
            return [b'{}']
        if env["PATH_INFO"] != "/v1/support":
            return reply("404 Not Found")
        if env["REQUEST_METHOD"] != "POST":
            return reply("405 Method Not Allowed")
        if env.get("wsgi.url_scheme") != "https":
            return reply("400 Bad Request")
        if env.get("CONTENT_TYPE", "").split(";")[0].strip() != "application/json":
            return reply("415 Unsupported Media Type")
        try:
            length = int(env.get("CONTENT_LENGTH", ""))
            if not 0 < length <= MAX_BODY:
                return reply("413 Payload Too Large")
            key = env.get("HTTP_IDEMPOTENCY_KEY", "")
            parsed = uuid.UUID(key)
            if key != str(parsed) or parsed.version != 4:
                return reply("400 Bad Request")
            address = ipaddress.ip_address(env["REMOTE_ADDR"]).compressed
            bucket = hashlib.blake2b(address.encode(), key=rate_secret, digest_size=20).hexdigest()
            data = validate(json.loads(env["wsgi.input"].read(length)))
            payload = json.dumps(data, sort_keys=True, ensure_ascii=False)
            digest = hashlib.sha256(payload.encode()).hexdigest()
        except (ValueError, KeyError, TypeError):
            return reply("422 Unprocessable Entity")
        with database(path) as db:
            db.execute("begin immediate")
            row = db.execute("select digest from messages where id=?", (key,)).fetchone()
            if row:
                return reply("202 Accepted" if row[0] == digest else "409 Conflict")
            now = int(time.time())
            if db.execute("select count(*) from messages where ip=? and time>?", (bucket, now - 3600)).fetchone()[0] >= MAX_HOURLY:
                return reply("429 Too Many Requests")
            db.execute("insert into messages (id, ip, time, digest, body) values (?,?,?,?,?)",
                       (key, bucket, now, digest, payload))
        return reply("202 Accepted")

    return app


def deliver_one(path, send, sender, recipient):
    with database(path) as db:
        db.execute("begin immediate")
        row = db.execute("select id, body from messages where sent=0 order by time limit 1").fetchone()
        if not row:
            return False
        key, payload = row
        data = json.loads(payload)
        message = EmailMessage()
        message["From"] = sender
        message["To"] = recipient
        message["Reply-To"] = data["email"]
        message["Subject"] = f"Erthi Ayat [{data['kind']}] {data['subject']}"
        message["Message-ID"] = f"<{key}@{sender.rsplit('@', 1)[1]}>"
        message.set_content((f"الاسم · {data['name']}\n\n" if data["name"] else "") + data["message"])
        send(message)
        db.execute("update messages set sent=1, body='' where id=?", (key,))
        db.execute("delete from messages where sent=1 and time<?", (int(time.time()) - 30 * 86400,))
    return True


def create_app():
    return make_app(os.environ["SUPPORT_DB"], bytes.fromhex(os.environ["SUPPORT_RATE_KEY"]))


def smtp_worker():
    path = os.environ["SUPPORT_DB"]
    sender, recipient = os.environ["SUPPORT_FROM"], os.environ["SUPPORT_TO"]
    host, port = os.environ["SUPPORT_SMTP_HOST"], int(os.environ.get("SUPPORT_SMTP_PORT", "465"))

    def send(message):
        with smtplib.SMTP_SSL(host, port, context=ssl.create_default_context(), timeout=10) as client:
            client.login(os.environ["SUPPORT_SMTP_USER"], os.environ["SUPPORT_SMTP_PASSWORD"])
            client.send_message(message)

    while True:
        try:
            if not deliver_one(path, send, sender, recipient):
                time.sleep(5)
        except (OSError, smtplib.SMTPException):
            time.sleep(30)


if __name__ == "__main__":
    smtp_worker()
