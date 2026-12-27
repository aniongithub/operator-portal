#!/usr/bin/env python3
import argparse
import base64
import os
import socket


def handshake(port: int, token: str | None) -> int:
    key = base64.b64encode(os.urandom(16)).decode()
    headers = [
        "GET / HTTP/1.1",
        f"Host: 127.0.0.1:{port}",
        "Upgrade: websocket",
        "Connection: Upgrade",
        f"Sec-WebSocket-Key: {key}",
        "Sec-WebSocket-Version: 13",
    ]
    if token is not None:
        headers.append(f"Authorization: Bearer {token}")
    request = "\r\n".join(headers) + "\r\n\r\n"
    with socket.create_connection(("127.0.0.1", port), timeout=10) as connection:
        connection.sendall(request.encode())
        response = connection.recv(4096).decode(errors="replace")
    return int(response.split(" ", 2)[1])


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, required=True)
    parser.add_argument("--token", required=True)
    args = parser.parse_args()

    missing = handshake(args.port, None)
    authenticated = handshake(args.port, args.token)
    if missing == 101:
        raise SystemExit("missing-token handshake was accepted")
    if authenticated != 101:
        raise SystemExit(f"authenticated handshake returned {authenticated}, expected 101")
    print(f"WebSocket auth: missing token rejected ({missing}); valid token accepted")


if __name__ == "__main__":
    main()
