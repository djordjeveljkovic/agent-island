# Security

Please use [private vulnerability reporting](https://github.com/djordjeveljkovic/agent-island/security/advisories/new) for security issues. Include the affected revision, OS versions, impact and minimal steps using synthetic data. Do not post pairing data, database files, logs containing task titles or Tailscale sign-in links in public issues.

## Trust boundaries

- The local bridge reads the T3 Code database with SQLite read-only mode. It sends run IDs, titles, links, status, timestamps, provider and activity categories. It does not execute approvals or send terminal output. Titles can contain sensitive information.
- Each installation generates its own TLS key, self-signed server certificate and random token. The Android app uses that certificate as its trust anchor and checks the server name before sending the token. The desktop checks the token before sending data. All paired clients with the same credentials see the same feed.
- Use a trusted computer and an authorized ADB transport. The pairing broadcast is restricted by Android's DUMP permission. Privileged software and authorized debug tools can access provisioning data. Turn debugging off after pairing.
- The bridge binds to loopback by default. Tailscale Serve exposes TCP 39843 inside your tailnet. Restrict access with tailnet policy. Never configure a public forward or Funnel for this service. The optional LAN listener checks the private subnet, interface and gateway neighbor entry. Those checks limit exposure and can be spoofed. Keep TLS and token validation enabled.
- Android grants broad notification access. Agent Island filters events by the official app package on device. The listener also hosts the network client. Mirroring can be switched off, but revoking listener access stops the client. Overlay permission lets the app draw on top of other apps. No Android camera permission is requested.
- The app stores recent results, task metadata and pairing credentials in private storage. Android backup is disabled. Clear removes the displayed history. Android notification history and duplicate-suppression IDs may remain. Clear app storage to erase local state. System lock-screen and notification privacy settings still apply.
- Built-in private networking is opt-in. It uses Tailscale coordination and may use DERP relays. The device identity is stored in Android no-backup storage. Disabling Private link stops the node. Remove the node in Tailscale to revoke access.

## Lost device

Stop the bridge, revoke the affected Tailscale device, replace the pairing token with a fresh 32-byte hex token under file mode 0600 and restart the bridge. Pair trusted clients again. If the TLS key was exposed, generate a fresh identity too. A new token alone will not close an already authenticated socket until the server stops.
