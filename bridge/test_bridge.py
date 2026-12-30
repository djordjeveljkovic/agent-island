import sqlite3
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import bridge

class FeedTest(unittest.TestCase):
    def test_run_lifecycle(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(bridge,'root',Path(directory)):
            (bridge.root/'environment-id').write_text('env')
            db=sqlite3.connect(bridge.root/'statev2.sqlite')
            db.executescript("""
            CREATE TABLE orchestration_v2_projection_threads(thread_id,title,archived_at,deleted_at);
            CREATE TABLE orchestration_v2_projection_runs(thread_id,run_id,requested_at,status,completed_at,provider);
            CREATE TABLE orchestration_v2_projection_runtime_requests(thread_id,kind,status,created_at);
            CREATE TABLE orchestration_v2_projection_turn_items(thread_id,run_id,type,status,ordinal);
            INSERT INTO orchestration_v2_projection_threads VALUES ('t','Project',NULL,NULL);
            INSERT INTO orchestration_v2_projection_runs VALUES ('t','r','2026-12-25T01:00:00Z','running',NULL,'codex');
            INSERT INTO orchestration_v2_projection_turn_items VALUES ('t','r','file_change','running',1);
            """)
            row=bridge.snapshot()[0]
            self.assertEqual(row[4],'Codex · Editing files')
            self.assertEqual(row[2],'env/t')
            db.execute("INSERT INTO orchestration_v2_projection_runtime_requests VALUES ('t','command','pending','2026-12-25T01:01:00Z')")
            db.commit()
            self.assertEqual(bridge.snapshot()[0][0],'Approval')
            db.execute("UPDATE orchestration_v2_projection_runs SET status='completed',completed_at='2026-12-25T01:02:00Z'")
            db.commit()
            self.assertEqual(bridge.snapshot(),[])
            done=bridge.snapshot('2026-12-25T01:01:00Z')[0]
            self.assertEqual(done[0],'Done')
            self.assertEqual(done[6],row[6])
            self.assertEqual(done[5]-row[3],120000)
            self.assertEqual(bridge.snapshot('2026-12-25T01:03:00Z'),[])
            db.close()

class TransportTest(unittest.TestCase):
    def test_tls_feed(self):
        import ssl, socket, threading
        import os, subprocess
        temp=tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        keys=Path(temp.name)
        subprocess.run(["bash",str(Path(__file__).with_name("setup-keys.sh"))],
            env={**os.environ,"AGENT_ISLAND_STATE":temp.name},check=True)
        with bridge.make_server(keys,0) as server, patch.object(bridge,'snapshot',return_value=[['Working','Test']]):
            worker=threading.Thread(target=server.serve_forever,daemon=True)
            worker.start()
            try:
                def connect(host='agent-island.invalid'):
                    client=ssl.create_default_context(cafile=str(keys/'feed.crt'))
                    return client.wrap_socket(socket.create_connection(server.server_address,3),server_hostname=host)
                with self.assertRaises(ssl.SSLCertVerificationError):
                    connect('wrong.invalid')
                with connect() as client:
                    client.sendall(b'invalid\n')
                    self.assertEqual(client.recv(1024),b'')
                with connect() as client:
                    client.sendall((keys/'pair.token').read_bytes())
                    self.assertEqual(bridge.json.loads(client.recv(1024)),[['Working','Test']])
            finally:
                server.shutdown()

class HomeNetworkTest(unittest.TestCase):
    def test_home_only(self):
        for address in ('0.0.0.0/0','8.8.8.8/24','100.65.2.3/24','192.168.1.12/16'):
            with self.assertRaises(ValueError):
                bridge.home_network({'address':address})
        profile=dict(address='10.42.7.20/24',device='example0',gateway='10.42.7.1',router='01:02:03:04:05:06')
        server=object.__new__(bridge.HomeServer)
        server.home=bridge.home_network(profile)
        server.config=profile
        with patch.object(bridge,'at_home',return_value=True):
            self.assertTrue(server.verify_request(None,('10.42.7.30',1234)))
            self.assertFalse(server.verify_request(None,('192.168.2.101',1234)))
        with patch.object(bridge,'at_home',return_value=False):
            self.assertFalse(server.verify_request(None,('10.42.7.30',1234)))

class PairingTest(unittest.TestCase):
    def test_reject_unexpected_addresses(self):
        import pair
        for home, tail in [(None, None), ('8.8.8.8', None), ('10.0.0.5; id', None), (None, '127.0.0.1')]:
            with self.assertRaises(ValueError):
                pair.provision('test', tail, home)

    def test_credentials_are_sent_on_stdin(self):
        import pair
        with patch.object(pair, 'credentials', return_value=('sample', 'test-secret')), \
             patch.object(pair.subprocess, 'check_output', return_value='package:example'), \
             patch.object(pair.subprocess, 'run') as runner:
            runner.return_value.returncode = 0
            runner.return_value.stdout = 'Broadcast completed: result=1'
            pair.provision('test', '100.80.1.2', '10.42.7.20')
            self.assertNotIn('test-secret', str(runner.call_args.args))
            self.assertIn('test-secret', runner.call_args.kwargs['input'])
