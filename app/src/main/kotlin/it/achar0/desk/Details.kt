package it.achar0.desk

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** What Home's GET /api/desk/details says. Each section is null when its source is down. */
data class Details(
  val weather: WeatherDetails?, val storage: Storage?, val network: Network?,
  val tailscale: List<TsDevice>?, val lan: List<LanDevice>?, val now: Long,
)
data class WeatherDetails(val hours: List<Hour>, val days: List<Day>)
/** `t` is epoch seconds; `rain` is the chance in %. */
data class Hour(val t: Long, val icon: String, val temp: Int, val rain: Int)
data class Day(val date: String, val icon: String, val min: Int, val max: Int, val rain: Int)
/** Bytes. `size` is null when Prometheus has no free ratio; `raid` = active to required disks. */
data class Storage(val free: Long, val size: Long?, val raid: Pair<Int, Int>?, val smartOk: Boolean?, val temps: List<Int>)
/** Speeds in bit/s, ping in ms; `netwatch` = unresolved netwatch problems. */
data class Network(val down: Double?, val median: Double?, val ping: Double?, val rx: Double?, val tx: Double?, val netwatch: Int?)
/** `seen` is epoch seconds, null when never seen. */
data class TsDevice(val name: String, val online: Boolean, val seen: Long?)
data class LanDevice(val name: String, val ip: String)

private fun JSONObject.obj(k: String) = if (isNull(k)) null else optJSONObject(k)
private fun JSONObject.arr(k: String) = if (isNull(k)) null else optJSONArray(k)
private fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeUnless { it.isNaN() }
private fun <T> JSONArray.map(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }

fun parseDetails(json: String): Details {
  val o = JSONObject(json)
  val weather = o.obj("weather")?.let { w ->
    WeatherDetails(
      w.arr("hours")?.map { Hour(it.getLong("t"), it.getString("icon"), it.getInt("temp"), it.optInt("rain")) } ?: emptyList(),
      w.arr("days")?.map { Day(LocalDate.parse(it.getString("date")).toString(), it.getString("icon"), it.getInt("min"), it.getInt("max"), it.optInt("rain")) } ?: emptyList(),
    )
  }
  val storage = o.obj("storage")?.let { s ->
    val raid = s.arr("raid")?.let { it.getInt(0) to it.getInt(1) }
    val temps = s.arr("temps")?.let { t -> (0 until t.length()).map { t.getInt(it) } } ?: emptyList()
    Storage(s.getLong("free"), s.num("size")?.toLong(), raid, if (s.isNull("smart_ok")) null else s.getBoolean("smart_ok"), temps)
  }
  val network = o.obj("network")?.let { n ->
    Network(n.num("down"), n.num("median"), n.num("ping"), n.num("rx"), n.num("tx"), n.num("netwatch")?.toInt())
  }
  val tailscale = o.arr("tailscale")?.map { TsDevice(it.getString("name"), it.getBoolean("online"), it.num("seen")?.toLong()) }
  val lan = o.arr("lan")?.map { LanDevice(it.getString("name"), it.getString("ip")) }
  return Details(weather, storage, network, tailscale, lan, o.getLong("now"))
}

sealed interface DetailsFetch {
  data class Ok(val details: Details) : DetailsFetch
  data object BadToken : DetailsFetch
  data class Failed(val code: Int) : DetailsFetch
  data object Unreachable : DetailsFetch
}

/** Same rules as [fetchOf]: `body` is read only on 200; a body that isn't our JSON (or has a bad date)
 *  counts as unreachable, so the screens never draw malformed data. */
fun detailsOf(code: Int, body: () -> String): DetailsFetch = when (code) {
  200 -> try { DetailsFetch.Ok(parseDetails(body())) } catch (e: RuntimeException) { DetailsFetch.Unreachable }
  401 -> DetailsFetch.BadToken
  else -> DetailsFetch.Failed(code)
}
