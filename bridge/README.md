# Desktop bridge

The bridge reads the local T3 Code database in read-only mode every three seconds. It refreshes unchanged snapshots every 18 seconds. On reconnect it includes up to five minutes of recent results. An expired feed stops driving the live card after 45 seconds.

## Prepare the computer

Use Python 3.11+, Bash, OpenSSL, ADB and a working desktop installation. Run commands from the repository root. Keep the generated credentials out of your checkout.

```sh
export state="$HOME/.local/share/agent-island-community"
bash bridge/setup-keys.sh
python3 -c 'import sys; sys.path.insert(0, "bridge"); import bridge; print(len(bridge.snapshot()), "active tasks")'
```

The default database directory is `~/.t3/userdata`. Set T3_USERDATA to an absolute directory containing environment-id and statev2.sqlite if needed. The optional AGENT_ISLAND_STATE variable changes where the bridge and pairing script look for credentials. Use the same values when running the service. An unsupported schema requires a bridge update.

Choose one or both routes before starting the bridge.

### Direct Wi-Fi on Linux

This opt-in listener supports a private IPv4 /24 with a stable computer address. Use `ip -4 addr`, `ip route` and `ip neigh` to find the computer address, interface, gateway and router MAC. Create `$state/home.json` using your own values in place of these examples.

```json
{
  "address": "10.42.7.20/24",
  "gateway": "10.42.7.1",
  "router": "02:00:00:00:00:01",
  "device": "eth0"
}
```

The listener is available only while the router entry matches the Linux neighbor table. Allow TCP 39843 from your trusted local subnet if your firewall requires it. Do not forward the port from the internet. Remove home.json and restart the bridge to disable LAN reception.

### Remote access with Tailscale

Install Tailscale on the computer and join your private tailnet. Review the existing Serve configuration before adding a listener. Use a free port 39843 on this node.

```sh
tailscale serve status
tailscale serve --bg --tcp=39843 tcp://127.0.0.1:39843
tailscale ip -4
```

This forwards a raw private TCP connection to the TLS-protected loopback service. Use tailnet access rules to restrict the port. Do not use Funnel. The built-in phone client runs inside Agent Island and does not require a system VPN.

## Run and pair

Start the bridge in one terminal and keep it running.

```sh
python3 bridge/bridge.py
```

Authorize a trusted computer for USB or wireless debugging. Select the exact device in a second terminal. The example below uses both routes. Omit the unused flag for a single route. Every pairing replaces the previous route list.

```sh
adb devices -l
python3 bridge/pair.py --device YOUR_DEVICE --home 10.42.7.20 --tail "$(tailscale ip -4)"
```

Reopen Agent Island. Allow local network access for **Home Wi-Fi** on Android 17+. To use **Private link**, enable it and sign in to the same tailnet. Approve the node named agent-island-android if your policy requires it. The phone tries direct Wi-Fi, an available device VPN, then the embedded private client. Confirm the connection status in the app. Turn off debugging when finished.

## Optional login service

Stop the foreground bridge before installing the user service. This example assumes the default state directory, systemd and Python at /usr/bin/python3.

```sh
install -Dm600 bridge/bridge.py "$HOME/.local/share/agent-island-community/bridge.py"
install -Dm644 bridge/agent-island.service "$HOME/.config/systemd/user/agent-island-community.service"
systemctl --user daemon-reload
systemctl --user enable --now agent-island-community.service
systemctl --user status agent-island-community.service
```

Copy the updated bridge and restart the unit after upgrades. To stop it, run `systemctl --user disable --now agent-island-community.service`. If you configured Tailscale Serve specifically for this bridge, remove the matching listener with `tailscale serve --tcp=39843 off`. See [security and revocation](../SECURITY.md).
