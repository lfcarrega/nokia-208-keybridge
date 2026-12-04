#!/usr/bin/env python3
import socket, subprocess, sys

mac, ch = sys.argv[1], int(sys.argv[2])

# tecla (código J2ME) -> comando a executar
MAP = {
    35: "openrgb -m direct -c ffffff -b 0 && sleep 1s && openrgb -m direct -c ff0000 -b 100 && sleep 1s && openrgb -m direct -c 00ff00 -b 100 && sleep 1s && openrgb -m direct -c 0000ff -b 100 && sleep 1s && openrgb -m direct -c ffffff -b 0",     # tecla #
}

s = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM)
s.connect((mac, ch))
print("conectado, aperta teclas no celular...")

buf = b""
while True:
    data = s.recv(64)
    if not data:
        break
    buf += data
    while b"\n" in buf:
        line, buf = buf.split(b"\n", 1)
        try:
            code = int(line)
        except ValueError:
            continue
        print("tecla:", code)
        cmd = MAP.get(code)
        if cmd:
            subprocess.Popen(cmd, shell=True)
