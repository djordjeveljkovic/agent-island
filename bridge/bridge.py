"""Read-only Agent Island feed over Tailscale Serve and opt-in home LAN."""
import hmac
import os
import re
import ipaddress
import socketserver
import ssl
import threading
import datetime
import json
import pathlib
import sqlite3
import time
import urllib.parse

root = pathlib.Path(os.environ.get("T3_USERDATA", pathlib.Path.home() / ".t3/userdata")).expanduser().resolve()
directory = pathlib.Path(os.environ.get("AGENT_ISLAND_STATE", pathlib.Path.home() / ".local/share/agent-island-community")).expanduser().resolve()
query = """
SELECT t.title,r.thread_id,r.requested_at,q.kind,r.status,r.completed_at,r.provider,r.run_id
FROM orchestration_v2_projection_runs r
JOIN orchestration_v2_projection_threads t ON t.thread_id=r.thread_id
LEFT JOIN orchestration_v2_projection_runtime_requests q
ON r.status='running' AND q.thread_id=r.thread_id AND q.status='pending' AND q.created_at >= r.requested_at
WHERE (r.status='running' OR r.completed_at>=?) AND t.archived_at IS NULL AND t.deleted_at IS NULL
ORDER BY r.status='running' DESC, q.kind IS NULL, r.completed_at DESC,r.requested_at DESC LIMIT 40
"""

actions = {
    "command_execution":"Running a command", "file_change":"Editing files",
    "web_search":"Searching the web", "file_search":"Searching files",
    "dynamic_tool":"Using a tool", "subagent":"Working with another agent",
    "assistant_message":"Writing a response", "todo_list":"Updating the plan",
    "compaction":"Summarizing context", "secret_request":"Waiting for a credential",
}
def snapshot(since="9999"):
    env = (root/'environment-id').read_text().strip()
    db = sqlite3.connect((root/'statev2.sqlite').as_uri()+'?mode=ro', uri=True, timeout=1)
    try:
        rows = {}
        for title,thread,started,kind,status,ended,provider,run in db.execute(query,(since,)):
            phase = 'Working' if not kind else 'Input' if kind in ('user_input','mcp-elicitation') else 'Approval'
            detail = {'Input':'Waiting for your answer','Approval':'Needs approval'}.get(phase,'Working')
            if status != 'running':
                phase = {'completed':'Done','failed':'Failed'}.get(status,'Stopped')
                detail = status.capitalize()
            elif not kind:
                item = db.execute("""SELECT type,status FROM orchestration_v2_projection_turn_items
                    WHERE thread_id=? AND run_id=? ORDER BY ordinal DESC LIMIT 1""",(thread,run)).fetchone()
                if item and item[1]=='running':
                    detail = actions.get(item[0],detail)
            path = '/'.join(urllib.parse.quote(x, safe='') for x in (env, thread))
            stamp = int(datetime.datetime.fromisoformat(started).timestamp()*1000)
            finish = int(datetime.datetime.fromisoformat(ended).timestamp()*1000) if ended else 0
            name = provider.replace('_',' ').title() if provider else 'Agent'
            rows.setdefault(run,[phase,' '.join(title.split())[:100] or 'Agent task',path,stamp,
                                 name+' · '+detail,finish,run])
        return list(rows.values())
    finally:
        db.close()

class Feed(socketserver.BaseRequestHandler):
    def handle(self):
        self.request.settimeout(8)
        try:
            with self.server.tls.wrap_socket(self.request,server_side=True) as sock:
                with sock.makefile('rb') as reader:
                    supplied=reader.readline(80).strip()
                if not hmac.compare_digest(supplied,self.server.token):
                    return
                print("Paired phone connected",flush=True)
                previous=None
                sent=0
                cursor=time.time()-300
                while True:
                    stamp=time.time()
                    since=datetime.datetime.fromtimestamp(cursor-6,datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%S.000Z')
                    rows=snapshot(since)
                    if rows!=previous or time.monotonic()-sent>=18:
                        packet=json.dumps(rows,ensure_ascii=False,separators=(',',':')).encode()
                        sock.sendall(packet+b'\n')
                        sent=time.monotonic()
                        previous=rows
                    cursor=stamp
                    time.sleep(3)
        except (OSError,sqlite3.Error,ValueError):
            return

class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address=True
    daemon_threads=True
    slots=threading.BoundedSemaphore(8)
    def process_request(self,request,address):
        if self.slots.acquire(blocking=False):
            super().process_request(request,address)
        else:
            self.shutdown_request(request)
    def process_request_thread(self,request,address):
        try:
            super().process_request_thread(request,address)
        finally:
            self.slots.release()

def home_network(config):
    address=ipaddress.IPv4Interface(config['address'])
    if address.network.prefixlen!=24 or not any(address.network.subnet_of(ipaddress.ip_network(block))
            for block in ('192.168.0.0/16','172.16.0.0/12','10.0.0.0/8')):
        raise ValueError('Expected private home /24')
    return address

def at_home(config):
    with open('/proc/net/arp') as table:
        return any(len(row)==6 and row[0]==config['gateway'] and row[3]==config['router']
                   and row[5]==config['device'] for row in map(str.split,table))

class HomeServer(Server):
    slots=threading.BoundedSemaphore(4)
    def verify_request(self,request,address):
        return ipaddress.ip_address(address[0]) in self.home.network and at_home(self.config)

def make_server(folder,port=39843,home=None):
    tls=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    tls.minimum_version=ssl.TLSVersion.TLSv1_3
    tls.load_cert_chain(folder/'feed.crt',folder/'feed.key')
    token=(folder/'pair.token').read_bytes().strip()
    if not re.fullmatch(rb'[0-9a-f]{64}',token):
        raise ValueError('Pairing not configured')
    if home:
        interface=home_network(home)
        server=HomeServer((str(interface.ip),port),Feed)
        server.home,server.config=interface,home
    else:
        server=Server(('127.0.0.1',port),Feed)
    server.tls=tls
    server.token=token
    return server

def serve_home(config):
    while True:
        try:
            if at_home(config):
                with make_server(directory,home=config) as server:
                    server.timeout=5
                    while at_home(config):
                        server.handle_request()
        except OSError:
            pass
        time.sleep(5)

if __name__=='__main__':
    profile=directory/'home.json'
    if profile.is_file():
        config=json.loads(profile.read_text())
        network=home_network(config).network
        if ipaddress.ip_address(config['gateway']) not in network or not config['device'] or not config['router']:
            raise ValueError('Check the gateway, device and router in home.json')
        threading.Thread(target=serve_home,args=(config,),daemon=True).start()
    with make_server(directory) as server:
        server.serve_forever()
