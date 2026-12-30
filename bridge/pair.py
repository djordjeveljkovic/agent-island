"""Provision only the explicitly selected ADB target. Never print pairing data."""
import argparse
import base64
import ipaddress
import re
import ssl
import subprocess
import bridge

PACKAGE = "io.github.djordjeveljkovic.agentisland"


def credentials(folder):
    cert = ssl.PEM_cert_to_DER_cert((folder / "feed.crt").read_text())
    token = (folder / "pair.token").read_text().strip()
    if not re.fullmatch("[0-9a-f]{64}", token):
        raise ValueError("Invalid pairing file")
    return base64.b64encode(cert).decode(), token


def provision(device, tail=None, home=None):
    if not tail and not home:
        raise ValueError("Specify --tail or --home, or both")
    extra = ""
    if tail:
        ip = ipaddress.IPv4Address(tail)
        if ip not in ipaddress.ip_network("100.64.0.0/10"):
            raise ValueError("Expected a Tailscale IPv4 address")
        extra += f" --es address {ip}"
    if home:
        ip = ipaddress.IPv4Address(home)
        bridge.home_network({"address": f"{ip}/24"})
        extra += f" --es home {ip}"
    cert, token = credentials(bridge.directory)
    adb = ["adb", "-s", device]
    check = subprocess.check_output(adb + ["shell", "pm", "path", PACKAGE], text=True)
    if not check.startswith("package:"):
        raise ValueError("Install Agent Island on the selected device first")
    message = f"am broadcast -n {PACKAGE}/.PairReceiver{extra} --es cert {cert} --es token {token}\n"
    result = subprocess.run(adb + ["shell", "-T", "sh"], input=message, text=True,
                            capture_output=True, timeout=15)
    if result.returncode or "result=1" not in result.stdout:
        raise RuntimeError("Pairing failed. Check the device and installed build.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True, help="Serial from adb devices")
    parser.add_argument("--tail", help="Computer's Tailscale IPv4 address")
    parser.add_argument("--home", help="Computer's private LAN IPv4 address")
    args = parser.parse_args()
    provision(args.device, args.tail, args.home)
    print("Paired. Reopen Agent Island to review connection settings.")
