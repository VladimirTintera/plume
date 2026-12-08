package eu.tintera.plume.core.location

/** OpenStreetMap: na desktopu není mapová aplikace, kterou by šlo předpokládat. */
actual fun mapsUrl(latitude: Double, longitude: Double): String =
    "https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=16/$latitude/$longitude"

actual fun mapsSearchUrl(query: String): String =
    "https://www.openstreetmap.org/search?query=${encodeQueryParameter(query)}"
