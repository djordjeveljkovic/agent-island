// An outbound-only userspace node. App TLS stays end-to-end inside this stream.
package main

import "C"
import (
	"context"
	"io"
	"net"
	"net/netip"
	"os"
	"strings"
	"sync"
	"sync/atomic"
	"tailscale.com/net/netmon"
	"tailscale.com/tsnet"
	"time"
)

var iface atomic.Pointer[netmon.Interface]

func init() {
	netmon.RegisterInterfaceGetter(func() ([]netmon.Interface, error) {
		if v := iface.Load(); v != nil {
			return []netmon.Interface{*v}, nil
		}
		return nil, nil
	})
}
func updateNetwork(data string) {
	parts := strings.Fields(data)
	if len(parts) < 2 {
		return
	}
	n := netmon.Interface{Interface: &net.Interface{Name: parts[0], Index: 1, MTU: 1500, Flags: net.FlagUp | net.FlagRunning}, AltAddrs: []net.Addr{}}
	for _, a := range parts[1:] {
		ip, subnet, e := net.ParseCIDR(a)
		if e == nil {
			subnet.IP = ip
			n.AltAddrs = append(n.AltAddrs, subnet)
		}
	}
	iface.Store(&n)
	netmon.UpdateLastKnownDefaultRouteInterface(parts[0])
}

var mu sync.Mutex
var node *tsnet.Server

func discard(string, ...any) {}
func open(dir, host, port, nonce string) string {
	mu.Lock()
	defer mu.Unlock()
	if node == nil {
		if os.MkdirAll(dir, 0700) != nil {
			return "Storage unavailable"
		}
		n := &tsnet.Server{Dir: dir, Hostname: "agent-island-android", UserLogf: discard, Logf: discard}
		if err := n.Start(); err != nil {
			return "Private network startup failed"
		}
		node = n
	}
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	client, err := node.LocalClient()
	if err != nil {
		return "Private node not ready"
	}
	st, err := client.StatusWithoutPeers(ctx)
	if err != nil {
		return "Checking private connection"
	}
	if st.AuthURL != "" {
		return st.AuthURL
	}
	if st.BackendState == "NeedsMachineAuth" {
		return "Device approval required"
	}
	if st.BackendState != "Running" {
		return "Connecting private network"
	}
	if port == "" {
		return "Ready"
	}
	ip, err := netip.ParseAddr(host)
	if err != nil || !netip.MustParsePrefix("100.64.0.0/10").Contains(ip) {
		return "Invalid laptop address"
	}
	peer, err := node.Dial(ctx, "tcp", net.JoinHostPort(host, "39843"))
	if err != nil {
		return "Laptop unavailable"
	}
	local, err := net.DialTimeout("tcp4", "127.0.0.1:"+port, time.Second)
	if err != nil {
		peer.Close()
		return "Local connection failed"
	}
	if _, err = io.WriteString(local, nonce); err != nil {
		local.Close()
		peer.Close()
		return "Local connection failed"
	}
	relay := func(dst, src net.Conn) { defer dst.Close(); defer src.Close(); io.Copy(dst, src) }
	go relay(local, peer)
	go relay(peer, local)
	return "OK"
}

//export privateConnect
func privateConnect(dir, host, port, nonce, network *C.char) *C.char {
	updateNetwork(C.GoString(network))
	return C.CString(open(C.GoString(dir), C.GoString(host), C.GoString(port), C.GoString(nonce)))
}

//export privateStop
func privateStop() {
	mu.Lock()
	defer mu.Unlock()
	if node != nil {
		node.Close()
		node = nil
	}
}
func main() {}
