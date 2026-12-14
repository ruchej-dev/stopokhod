import socket, time, math, sys, os

PORT = 5554  # порт эмулятора (см. adb devices)
TOKEN_FILE = os.path.expanduser("~/.emulator_console_auth_token")
token = open(TOKEN_FILE).read().strip()

s = socket.create_connection(("127.0.0.1", PORT), timeout=5)
f = s.makefile("rw", buffering=1)

def read_until_ok(limit=20):
    out = []
    for _ in range(limit):
        line = f.readline()
        if not line:
            break
        out.append(line.strip())
        if line.strip() == "OK":
            break
    return out

read_until_ok()                    # приветствие
f.write(f"auth {token}\n"); read_until_ok()

duration, freq, amp = 12.0, 2.0, 3.0   # 12 секунд «ходьбы», 2 шага/с, 3 м/с²
step_ms = 50                           # 20 Гц
n = int(duration * 1000 / step_ms)
t0 = time.time()
sent = 0
for i in range(n):
    t = i * step_ms / 1000.0
    g = 9.81 + amp * math.sin(2 * math.pi * freq * t)
    f.write(f"sensor set acceleration 0:0:{g:.3f}\n")
    read_until_ok(limit=3)
    sent += 1
    target = t0 + (i + 1) * step_ms / 1000.0
    sleep = target - time.time()
    if sleep > 0:
        time.sleep(sleep)
# успокаиваем датчик
f.write("sensor set acceleration 0:0:9.81\n"); read_until_ok(limit=3)
s.close()
print(f"отправлено {sent} отсчётов за {time.time()-t0:.1f} с")
