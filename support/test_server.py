import io
import json
import tempfile
import unittest
import uuid
from pathlib import Path
from server import make_app, deliver_one

class SupportTest(unittest.TestCase):
    def test_accepts_once_and_delivers_to_test_inbox(self):
        with tempfile.TemporaryDirectory() as document:
            database = Path(document) / "inbox.db"
            app = make_app(database, b"x" * 32)
            draft = dict(name="", email="sender@example.test", kind="bug", subject="اختبار", message="رسالة اصطناعية")
            def post(key, payload):
                body = json.dumps(payload).encode()
                statuses = []
                app({"PATH_INFO": "/v1/support", "REQUEST_METHOD":"POST",
                     "REMOTE_ADDR": "192.0.2.1", "HTTP_IDEMPOTENCY_KEY": key, "wsgi.url_scheme":"https",
                     "CONTENT_TYPE":"application/json", "CONTENT_LENGTH":str(len(body)),
                     "wsgi.input":io.BytesIO(body)}, lambda status, _: statuses.append(status))
                return statuses[0]
            key = str(uuid.uuid4())
            self.assertEqual(post(key, draft), "202 Accepted")
            self.assertEqual(post(key, draft), "202 Accepted")
            self.assertEqual(post(key, dict(draft, message="other")), "409 Conflict")
            self.assertEqual(post(str(uuid.uuid4()), dict(draft, email="bad\nheader")), "422 Unprocessable Entity")
            inbox = []
            self.assertTrue(deliver_one(database, inbox.append, "support@example.test", "test@example.test"))
            self.assertFalse(deliver_one(database, inbox.append, "support@example.test", "test@example.test"))
            self.assertEqual(inbox[0]["Reply-To"], draft["email"])
            self.assertEqual(inbox[0]["To"], "test@example.test")
            self.assertIn(draft["message"], inbox[0].get_content())
            for _ in range(4):
                self.assertEqual(post(str(uuid.uuid4()), draft), "202 Accepted")
            self.assertEqual(post(str(uuid.uuid4()), draft), "429 Too Many Requests")

    def test_https_to_smtp_sink(self):
        from http.client import HTTPSConnection
        import smtplib
        import socketserver
        import ssl
        import subprocess
        import threading
        from email import policy
        from email.parser import BytesParser
        from wsgiref.simple_server import make_server, WSGIRequestHandler

        class Quiet(WSGIRequestHandler):
            def log_message(self, *_):
                pass

        inbox = []
        class Sink(socketserver.StreamRequestHandler):
            def handle(self):
                self.wfile.write(b"220 fixture\r\n")
                while line := self.rfile.readline():
                    if line.upper().startswith(b"QUIT"):
                        self.wfile.write(b"221 bye\r\n")
                        break
                    if line.upper().startswith(b"DATA"):
                        self.wfile.write(b"354 message\r\n")
                        lines = []
                        while (part := self.rfile.readline()) not in (b"", b".\r\n"):
                            lines.append(part[1:] if part.startswith(b"..") else part)
                        inbox.append(BytesParser(policy=policy.default).parsebytes(b"".join(lines)))
                    self.wfile.write(b"250 ok\r\n")

        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            db, key, cert = (root / name for name in ("messages.sqlite", "tls.key", "tls.pem"))
            subprocess.run(["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "1",
                            "-subj", "/CN=localhost", "-addext", "subjectAltName=DNS:localhost",
                            "-keyout", key, "-out", cert], check=True, capture_output=True)
            service = make_app(db, b"x" * 32)

            def https_app(env, respond):
                env["wsgi.url_scheme"] = "https"
                return service(env, respond)

            with make_server("127.0.0.1", 0, https_app, handler_class=Quiet) as http, \
                 socketserver.TCPServer(("127.0.0.1", 0), Sink) as mail:
                tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
                tls.load_cert_chain(cert, key)
                http.socket = tls.wrap_socket(http.socket, server_side=True)
                threads = [threading.Thread(target=server.handle_request, daemon=True) for server in (http, mail)]
                for thread in threads:
                    thread.start()
                request = HTTPSConnection("localhost", http.server_port,
                    context=ssl.create_default_context(cafile=str(cert)), timeout=5)
                body = json.dumps(dict(name="", email="synthetic@example.test", subject="اختبار HTTPS",
                                       message="رسالة اختبار اصطناعية", kind="bug")).encode()
                request.request("POST", "/v1/support", body=body,
                    headers={"Content-Type": "application/json", "Idempotency-Key": str(uuid.uuid4())})
                reply = request.getresponse()
                self.assertEqual(reply.status, 202)
                reply.read()
                request.close()

                def send(message):
                    with smtplib.SMTP("127.0.0.1", mail.server_address[1], timeout=5) as smtp:
                        smtp.send_message(message)

                self.assertTrue(deliver_one(db, send, "sender@example.test", "sink@example.test"))
                for thread in threads:
                    thread.join(5)
                self.assertEqual(len(inbox), 1)
                self.assertEqual(inbox[0]["Reply-To"], "synthetic@example.test")
                self.assertEqual(inbox[0]["To"], "sink@example.test")
                self.assertIn("رسالة اختبار اصطناعية", inbox[0].get_content())
