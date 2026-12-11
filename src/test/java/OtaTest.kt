package br.com.frenchdiag.gauge
import org.junit.Assert.*
import org.junit.Test
import java.net.*
import java.security.MessageDigest
import java.io.*
class OtaTest {
 private fun image():ByteArray {
  val raw=ByteArray(65536)
  raw[0]=0xe9.toByte();raw[23]=1;Ota.marker.toByteArray().copyInto(raw,64)
  return raw+MessageDigest.getInstance("SHA-256").digest(raw)
 }
 @Test fun checkFiles(){
  val real=File("../fw/.pio/build/esp32dev/firmware.bin");if(real.exists())real.inputStream().use{Ota.image(it)}
  val b=image()
  assertArrayEquals(b,Ota.image(b.inputStream()))
  for(bad in listOf(ByteArray(4096)+b,b.copyOf(4000),b.clone().also{it[200]=1},ByteArray(Ota.max+1))){
   assertTrue(runCatching{Ota.image(bad.inputStream())}.isFailure)
  }
 }
 @Test fun probeReturnsVersionAndFreeSpace(){
  val server=ServerSocket(0,10,InetAddress.getByName("127.0.0.1"))
  val token="B".repeat(32)
  val worker=kotlin.concurrent.thread(isDaemon=true){
   server.accept().use{socket->
    val input=socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
    while(true){if(input.readLine().isEmpty())break}
    val answer=Ota.marker+" G6.4 "+Ota.max+" "+token
    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: "+answer.length+"\r\n\r\n"+answer).toByteArray())
   }
  }
  try{
   val open={URL("http://127.0.0.1:"+server.localPort+"/ota").openConnection() as HttpURLConnection}
   val info=Ota.probe(open)
   assertEquals("G6.4",info.version)
   assertEquals(Ota.max,info.freeBytes)
   assertEquals(token,info.token)
  }finally{server.close();worker.join(500)}
 }
 @Test fun transfer(){
  val server=ServerSocket(0,10,InetAddress.getByName("127.0.0.1"))
  val real=File("../fw/.pio/build/esp32dev/firmware.bin");val b=if(real.exists()) real.inputStream().use{Ota.image(it)} else image();println("Transfer test bytes="+b.size);val token="A".repeat(32)
  val worker=kotlin.concurrent.thread(isDaemon=true){
   repeat(5){step->server.accept().use{socket->
    val input=socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
    val get=input.readLine().startsWith("GET")
    val h=mutableMapOf<String,String>()
    while(true){val line=input.readLine();if(line.isEmpty())break;h[line.substringBefore(":").lowercase()]=line.substringAfter(":").trim()}
    val answer=if(get) Ota.marker+" G6.0 "+Ota.max+" "+token else {
     val chars=CharArray(h.getValue("content-length").toInt())
     var n=0;while(n<chars.size){val z=input.read(chars,n,chars.size-n);require(z>0);n+=z}
     val boundary=h.getValue("content-type").substringAfter("boundary=")
     val payload=String(chars).substringAfter("\r\n\r\n").substringBefore("\r\n--"+boundary).toByteArray(Charsets.ISO_8859_1)
     if(step==2&&payload.contentEquals(b)&&h["x-session"]==token&&h["x-size"]==b.size.toString()&&h["x-sha256"]==Ota.hash(b))"GAUGE_OK" else "INVALID"
    }
    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: "+answer.length+"\r\n\r\n"+answer).toByteArray())
   }}
  }
  try{
   val open={URL("http://127.0.0.1:"+server.localPort+"/ota").openConnection() as HttpURLConnection}
   assertTrue(Ota.transfer(open,null,progress={}).contains("G6.0"))
   var progress=0
   assertTrue(Ota.transfer(open,b,progress={progress=it}).contains("confirmada"));assertEquals(100,progress)

   assertTrue(runCatching{Ota.transfer(open,b,progress={})}.isFailure)
  }finally{server.close();worker.join(500)}
 }
}
