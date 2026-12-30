package io.github.djordjeveljkovic.agentisland

import android.app.*
import android.content.*
import android.net.*
import android.os.*
import android.util.Base64
import org.json.JSONArray
import java.net.*
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.concurrent.Executors
import javax.net.ssl.*

private const val pairing="pairing"
private const val feedName="agent-island.invalid"
private val tailAddress=Regex("""100\.(?:6[4-9]|[7-9][0-9]|1[01][0-9]|12[0-7])\.(?:[0-9]{1,3})\.(?:[0-9]{1,3})""")

// Provisioned once over the already paired Android debug connection. Never include
// the token in resources, UI, log messages or outbound network diagnostics.
class PairReceiver:BroadcastReceiver() {
    override fun onReceive(ctx:Context, intent:Intent) {
        val ip=intent.getStringExtra("address").orEmpty()
        val home=intent.getStringExtra("home").orEmpty()
        if(ip.isEmpty() && home.isEmpty()) return
        if(ip.isNotEmpty() && (!tailAddress.matches(ip) || !android.net.InetAddresses.isNumericAddress(ip))) return
        if(home.isNotEmpty() && (!android.net.InetAddresses.isNumericAddress(home) ||
            !android.net.InetAddresses.parseNumericAddress(home).isSiteLocalAddress || ':' in home)) return
        val token=intent.getStringExtra("token") ?: return
        val pin=intent.getStringExtra("cert") ?: return
        if(!Regex("[0-9a-f]{64}").matches(token)) return
        if(runCatching { tlsFactory(pin) }.isFailure) return
        ctx.getSharedPreferences(pairing,0).edit().putString("address",ip).putString("homeIP",home).putString("cert",pin)
            .putString("token",token).apply()
        NetworkFeed.current?.apply { reconnect(); setup() }
        resultCode=1
    }
}

private fun tlsFactory(pin:String):SSLSocketFactory {
    val certificate=CertificateFactory.getInstance("X.509")
        .generateCertificate(Base64.decode(pin,Base64.DEFAULT).inputStream())
    val store=KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null,null)
        setCertificateEntry("laptop",certificate)
    }
    val trust=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
    return SSLContext.getInstance("TLS").apply { init(null,trust.trustManagers,null) }.socketFactory
}

internal object PrivateNode {
    init { System.loadLibrary("privatefeed") }
    external fun connect(dir:String,host:String,port:String,nonce:String,network:String):String
    external fun stop()
}
internal const val lanPermission="android.permission.ACCESS_LOCAL_NETWORK"

internal fun Context.lanAllowed()=Build.VERSION.SDK_INT<37 || checkSelfPermission(lanPermission)==android.content.pm.PackageManager.PERMISSION_GRANTED
internal fun Context.homeEnabled()=lanAllowed() && getSharedPreferences(prefs,0).getBoolean("home",true)

class NetworkFeed(private val context:Context,private val receive:(List<Task>)->Unit) {
    companion object {
        var current:NetworkFeed?=null
        @Volatile var status="Waiting for notification access"
        @Volatile var privateState="Set up mobile access"
        @Volatile var login:Uri?=null
        private val nodeWorker=Executors.newSingleThreadScheduledExecutor()
    }
    private val cm=context.getSystemService(ConnectivityManager::class.java)!!
    private val handler=Handler(Looper.getMainLooper())
    private val executor=Executors.newSingleThreadScheduledExecutor()
    private val config=context.getSharedPreferences(pairing,0)
    private val options=context.getSharedPreferences(prefs,0)
    private val dir=context.noBackupFilesDir.resolve("private-node").absolutePath
    private val mobile get()=options.getBoolean("mobile",false) && !config.getString("address",null).isNullOrEmpty()
    @Volatile private var generation=0
    @Volatile private var connection:Socket?=null
    @Volatile private var setupID=0
    private val callback=object:ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network:Network) { reconnect() }
        override fun onLost(network:Network) { reconnect() }
    }
    fun start() {
        current?.stop()
        current=this
        cm.registerDefaultNetworkCallback(callback,handler)
        reconnect()
        if(mobile) setup()
    }
    fun stop() {
        if(current!==this) return
        current=null
        generation++
        setupID++
        handler.removeCallbacksAndMessages(null)
        runCatching { cm.unregisterNetworkCallback(callback) }
        runCatching { connection?.close() }
        executor.shutdownNow()
        nodeWorker.execute { runCatching { PrivateNode.stop() } }
        status="Waiting for notification access"
    }
    // tsnet's Android network poll runs every ten minutes. Recreate its
    // transport on a different Android network, keeping the paired identity.
    private var nodeNetwork:Network?=null
    @Synchronized private fun privateCall(ip:String="",port:String="",nonce:String=""):String {
        val network=cm.activeNetwork ?: return "Offline"
        val result=runCatching {
            if(nodeNetwork!=null && nodeNetwork!=network) PrivateNode.stop()
            nodeNetwork=network
            val lp=cm.getLinkProperties(network)
            val data=lp?.interfaceName.orEmpty()+" "+lp?.linkAddresses.orEmpty().joinToString(" ") { it.toString() }
            PrivateNode.connect(dir,ip,port,nonce,data) }.getOrDefault("Private network unavailable")
        val uri=Uri.parse(result)
        login=uri.takeIf { it.scheme=="https" && it.host in setOf("login.tailscale.com","controlplane.tailscale.com") }
        privateState=when {
            login!=null -> "Tap to sign in to Tailscale"
            result=="Ready" || result=="OK" -> {
                if(!options.getBoolean("registered",false)) options.edit().putBoolean("registered",true).apply()
                "Ready"
            }
            result.contains("://") -> "Check sign-in provider"
            else -> result
        }
        return result
    }
    fun setup() {
        val id=++setupID
        if(!mobile) {
            login=null
            privateState="Disabled"
            nodeWorker.execute { runCatching { PrivateNode.stop() } }
            return
        }
        privateState="Checking mobile access"
        fun poll(attempt:Int) {
            if(id!=setupID || !mobile) return
            val result=privateCall()
            if(result=="Ready") {
                if(id!=setupID || !mobile) return
                if(!status.startsWith("Connected")) handler.post { reconnect() }
                else if(status!="Connected · Private link") {
                    val ip=config.getString("address",null) ?: return
                    val ok=runCatching {
                        embedded(ip).use { raw ->
                            raw.soTimeout=7000
                            val factory=tlsFactory(config.getString("cert","")!!)
                            (factory.createSocket(raw,feedName,39843,true) as SSLSocket).use { tls ->
                                tls.sslParameters=tls.sslParameters.apply { endpointIdentificationAlgorithm="HTTPS" }
                                tls.startHandshake()
                                tls.outputStream.write((config.getString("token","")!!+"\n").toByteArray())
                                JSONArray(tls.inputStream.bufferedReader().readLine()!!)
                            }
                        }
                    }.isSuccess
                    if(id==setupID) privateState=if(ok) "Ready" else "Retry private link"
                }
            } else if(attempt<100 && id==setupID) {
                nodeWorker.schedule({poll(attempt+1)},3,java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        nodeWorker.execute { poll(0) }
    }
    fun reconnect() {
        if(current!==this) return
        val id=++generation
        runCatching { connection?.close() }
        val ip=config.getString("address",null)
        if(ip==null) { status="Not paired · T3 notifications only"; return }
        status="Connecting to laptop"
        executor.execute { attempt(id,ip,2000L) }
    }
    private fun embedded(ip:String):Socket {
        // Accept a single authenticated loopback stream from our in-process tsnet dialer.
        ServerSocket(0,1,InetAddress.getByName("127.0.0.1")).use { listener ->
            listener.soTimeout=2500
            val nonce=java.util.UUID.randomUUID().toString()
            check(privateCall(ip,listener.localPort.toString(),nonce)=="OK")
            val raw=listener.accept()
            try {
                raw.soTimeout=2000
                val actual=ByteArray(nonce.length)
                java.io.DataInputStream(raw.inputStream).readFully(actual)
                check(actual.contentEquals(nonce.toByteArray()))
                return raw
            } catch(e:Exception) { raw.close(); throw e }
        }
    }
    private fun attempt(id:Int,ip:String,delay:Long) {
        if(id!=generation) return
        var next=(delay*2).coerceAtMost(20000L)
        val network=cm.activeNetwork
        val caps=network?.let { cm.getNetworkCapabilities(it) }
        val vpn=caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)==true
        val wifi=caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true
        android.util.Log.i("IslandLink","Route check wifi=$wifi vpn=$vpn mobile="+(caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)==true))
        val homeIP=config.getString("homeIP",null).orEmpty()
        val routes=buildList {
            if(network!=null && wifi && homeIP.isNotEmpty() && context.homeEnabled() &&
                cm.getLinkProperties(network)?.linkAddresses?.any {
                    it.address is Inet4Address && it.prefixLength>0 &&
                        IpPrefix(it.address,it.prefixLength).contains(InetAddresses.parseNumericAddress(homeIP))
                }==true) add("Home Wi-Fi")
            if(vpn && ip.isNotEmpty()) add("Device VPN")
            if(network!=null && mobile) add("Private link")
        }
        for(route in routes) {
            if(id!=generation) return
            try {
                val privateLink=route=="Private link"
                val home=route=="Home Wi-Fi"
                val factory=tlsFactory(config.getString("cert","")!!)
                val raw=if(privateLink) embedded(ip) else network!!.socketFactory.createSocket()
                raw.use {
                    connection=raw
                    if(id!=generation) return
                    if(!privateLink) raw.connect(InetSocketAddress(if(home) homeIP else ip,39843),if(home) 1600 else 4000)
                    raw.soTimeout=7000
                    (factory.createSocket(raw,feedName,39843,true) as SSLSocket).use { socket ->
                        socket.sslParameters=socket.sslParameters.apply { endpointIdentificationAlgorithm="HTTPS" }
                        socket.startHandshake()
                        socket.soTimeout=35000
                        socket.outputStream.write((config.getString("token","")!!+"\n").toByteArray())
                        val reader=socket.inputStream.bufferedReader()
                        while(id==generation) {
                            val line=reader.readLine() ?: break
                            val rows=JSONArray(line)
                            val tasks=(0 until rows.length()).map { Task(rows.getJSONArray(it)) }
                            if(id!=generation) return
                            if(status!="Connected · $route") android.util.Log.i("IslandLink","Feed received via $route")
                            next=2000L
                            status="Connected · $route"
                            handler.post { if(id==generation) receive(tasks) }
                        }
                    }
                }
            } catch(e:Exception) {
                if(id==generation) android.util.Log.i("IslandLink","$route unavailable: "+e.javaClass.simpleName)
            } finally { connection=null }
        }
        if(id!=generation) return
        status=if(options.getBoolean("mirror",true)) "T3 notifications only" else "Laptop disconnected"
        executor.schedule({attempt(id,ip,next)},delay,java.util.concurrent.TimeUnit.MILLISECONDS)
    }
}
