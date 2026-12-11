package br.com.gauge.wifi
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.io.*
import java.util.UUID

object Ota {
 const val marker="GAUGE-ESP32-GC9A01-OTA1"
 const val max=0x1e0000
 const val gaugeHost="http://192.168.4.1"
 fun hash(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)}
 /** Primeiros 12 caracteres do SHA-256, para mostrar no resumo de confirmação. */
 fun shortHash(b:ByteArray)=hash(b).take(12)
 fun image(input:InputStream):ByteArray {
  val out=ByteArrayOutputStream()
  val buf=ByteArray(8192)
  while(true){
   val n=input.read(buf)
   if(n<0)break
   require(out.size()+n<=max){"Arquivo grande demais. Extraia o BIN OTA do ZIP."}
   out.write(buf,0,n)
  }
  val b=out.toByteArray()
  require(b.size>=1024 && b[0]==0xe9.toByte() && b[12]==0.toByte() && b[13]==0.toByte() && b[23]==1.toByte() && String(b,Charsets.ISO_8859_1).contains(marker)){"Selecione o BIN OTA do Gauge G6 ou posterior. Imagens USB e ZIP são incompatíveis."}
  val md=MessageDigest.getInstance("SHA-256")
  md.update(b,0,b.size-32)
  require(md.digest().contentEquals(b.copyOfRange(b.size-32,b.size))){"Arquivo corrompido. Baixe novamente."}
  return b
 }
 /** Resposta do handshake GET /ota: versão instalada e espaço livre no gauge. */
 data class GaugeInfo(val version:String,val freeBytes:Int,val token:String)
 /** Etapas do envio, para mostrar ao usuário o que está acontecendo. */
 enum class Stage{UPLOADING,VALIDATING,DONE}
 /**
  * Handshake com o gauge: confirma que a rede é a Gauge-Setup e devolve a
  * versão instalada e o espaço livre. Lança IllegalArgumentException com
  * mensagem específica quando a rede não é a do gauge.
  */
 fun probe(open:()->HttpURLConnection):GaugeInfo{
  val h=open().apply{connectTimeout=6000;readTimeout=120000;instanceFollowRedirects=false;useCaches=false}
  try{
   require(h.responseCode==200){"OTA indisponível. A G5 precisa da instalação USB da G6."}
   val fields=h.inputStream.bufferedReader().use{it.readLine().orEmpty()}.split(" ")
   require(fields.size==4&&fields[0]==marker&&fields[3].matches(Regex("[0-9A-F]{32}"))){"Rede incompatível. Conecte ao Gauge-Setup."}
   return GaugeInfo(fields[1],fields[2].toInt(),fields[3])
  }finally{h.disconnect()}
 }
 fun transfer(open:()->HttpURLConnection,b:ByteArray?,progress:(Int)->Unit,onBytes:((Long,Long)->Unit)?=null,onStage:((Stage)->Unit)?=null):String{
  fun conn()=open().apply{connectTimeout=6000;readTimeout=120000;instanceFollowRedirects=false;useCaches=false}
  val info=probe(::conn)
  if(b==null)return "Conectado • "+info.version+" • "+info.freeBytes/1024+" KiB para atualização"
  require(b.size<=info.freeBytes){"Espaço insuficiente no Gauge."}
  val boundary="Gauge"+UUID.randomUUID().toString().replace("-","")
  val head=("--"+boundary+"\r\nContent-Disposition: form-data; name=\"firmware\"; filename=\"gauge.bin\"\r\nContent-Type: application/octet-stream\r\n\r\n").toByteArray()
  val end=("\r\n--"+boundary+"--\r\n").toByteArray()
  val c=conn()
  try{
   c.doOutput=true;c.requestMethod="POST"
   c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary)
   c.setRequestProperty("X-Session",info.token);c.setRequestProperty("X-Size",b.size.toString());c.setRequestProperty("X-SHA256",hash(b))
   c.setFixedLengthStreamingMode(head.size+b.size+end.size)
   onStage?.invoke(Stage.UPLOADING)
   c.outputStream.use{out->
    out.write(head)
    var pos=0
    while(pos<b.size){val n=minOf(16384,b.size-pos);out.write(b,pos,n);pos+=n;progress(pos*100/b.size);onBytes?.invoke(pos.toLong(),b.size.toLong())}
    out.write(end)
   }
   onStage?.invoke(Stage.VALIDATING)
   require(c.responseCode==200&&c.inputStream.bufferedReader().use{it.readText()}=="GAUGE_OK"){"O Gauge recusou a atualização. Confira a tela do aparelho."}
   onStage?.invoke(Stage.DONE)
   return "Gravação confirmada. Aguarde o reinício e confira a versão."
  }finally{c.disconnect()}
 }

 /** Imagem de abertura personalizada: 240x240 RGB565, enviada para /splash. */
 const val splashBytes=240*240*2
 fun splash(openPath:(String)->HttpURLConnection,b:ByteArray,progress:(Int)->Unit):String{
  require(b.size==splashBytes){"Imagem inválida para a abertura."}
  fun conn(path:String)=openPath(path).apply{connectTimeout=6000;readTimeout=120000;instanceFollowRedirects=false;useCaches=false}
  val info=probe{conn("/ota")}
  val boundary="Gauge"+UUID.randomUUID().toString().replace("-","")
  val head=("--"+boundary+"\r\nContent-Disposition: form-data; name=\"splash\"; filename=\"splash.bin\"\r\nContent-Type: application/octet-stream\r\n\r\n").toByteArray()
  val end=("\r\n--"+boundary+"--\r\n").toByteArray()
  val c=conn("/splash")
  try{
   c.doOutput=true;c.requestMethod="POST"
   c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary)
   c.setRequestProperty("X-Session",info.token);c.setRequestProperty("X-Size",b.size.toString());c.setRequestProperty("X-SHA256",hash(b))
   c.setFixedLengthStreamingMode(head.size+b.size+end.size)
   c.outputStream.use{out->
    out.write(head)
    var pos=0
    while(pos<b.size){val n=minOf(16384,b.size-pos);out.write(b,pos,n);pos+=n;progress(pos*100/b.size)}
    out.write(end)
   }
   require(c.responseCode==200&&c.inputStream.bufferedReader().use{it.readText()}=="SPLASH_OK"){"O Gauge recusou a imagem. Confira se a firmware já tem suporte à abertura personalizada."}
   return "Imagem de abertura salva no Gauge."
  }finally{c.disconnect()}
 }
 fun splashClear(openPath:(String)->HttpURLConnection):String{
  fun conn(path:String)=openPath(path).apply{connectTimeout=6000;readTimeout=30000;instanceFollowRedirects=false;useCaches=false}
  val info=probe{conn("/ota")}
  val c=conn("/splash-clear")
  try{
   c.doOutput=true;c.requestMethod="POST"
   c.setRequestProperty("X-Session",info.token)
   c.setFixedLengthStreamingMode(0)
   require(c.responseCode==200&&c.inputStream.bufferedReader().use{it.readText()}=="SPLASH_OK"){"O Gauge recusou voltar à abertura padrão."}
   return "Abertura padrão (DS) restaurada."
  }finally{c.disconnect()}
 }
}
