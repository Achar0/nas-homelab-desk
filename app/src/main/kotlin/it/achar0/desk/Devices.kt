package it.achar0.desk

import androidx.annotation.DrawableRes

enum class DeviceKind { APPLIANCE, NETWORK, TV, COMPUTER, PHONE, OTHER }

// Checked in order, first match wins: an appliance named after a phone brand is still an appliance.
private val KIND_RULES = listOf(
  DeviceKind.APPLIANCE to "kettle|plug|lamp|bulb|vacuum|purifier|fridge|washer",
  DeviceKind.NETWORK to "router|gateway|modem|vodafone|fritz|tp-?link|netgear|linksys|repeater|extender|mesh|^re\\d",
  DeviceKind.TV to "tv|bravia|chromecast|firetv",
  DeviceKind.COMPUTER to "desktop|laptop|macbook|imac|thinkpad|cachy|arch|ubuntu|\\bpc\\b",
  DeviceKind.PHONE to "iphone|phone|oppo|vivo|xiaomi|redmi|huawei|pixel|galaxy|samsung|oneplus",
).map { (kind, re) -> kind to Regex(re, RegexOption.IGNORE_CASE) }

/** Guess what a LAN device is from its hostname. */
fun deviceKind(name: String): DeviceKind =
  KIND_RULES.firstOrNull { (_, re) -> re.containsMatchIn(name) }?.first ?: DeviceKind.OTHER

@DrawableRes
fun DeviceKind.icon(): Int = when (this) {
  DeviceKind.APPLIANCE -> R.drawable.sym_kettle
  DeviceKind.NETWORK -> R.drawable.sym_router
  DeviceKind.TV -> R.drawable.sym_tv
  DeviceKind.COMPUTER -> R.drawable.sym_computer
  DeviceKind.PHONE -> R.drawable.sym_smartphone
  DeviceKind.OTHER -> R.drawable.sym_devices
}

private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

/** No hostname: the NAS reports the IP as the name. */
fun unnamed(d: LanDevice): Boolean = d.name == d.ip || IPV4.matches(d.name.trim())
