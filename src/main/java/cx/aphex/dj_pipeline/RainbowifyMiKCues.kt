package cx.aphex.dj_pipeline

import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/*
This code will parse the XML file, find all POSITION_MARK elements, and add color attributes based on
the value of the "Num" attribute. The modified XML will be written to a new file.
 */
fun main(args: Array<String>) {
    // Parse the XML file
    val factory = DocumentBuilderFactory.newInstance()
    val builder = factory.newDocumentBuilder()
    val document = builder.parse(args[0])

    // Find all POSITION_MARK elements
    val positionMarks = document.getElementsByTagName("POSITION_MARK")
    for (i in 0 until positionMarks.length) {
        val mark = positionMarks.item(i) as org.w3c.dom.Element

        // Check if the element has a "Num" attribute
        val num = mark.getAttribute("Num")
        if (num != "") {
            when (num) {
                "0" -> {
                    mark.setAttribute("Red", "0")
                    mark.setAttribute("Green", "204")
                    mark.setAttribute("Blue", "0")
                }

                "1" -> {
                    mark.setAttribute("Red", "204")
                    mark.setAttribute("Green", "204")
                    mark.setAttribute("Blue", "0")
                }

                "2" -> {
                    mark.setAttribute("Red", "204")
                    mark.setAttribute("Green", "136")
                    mark.setAttribute("Blue", "0")
                }

                "3" -> {
                    mark.setAttribute("Red", "0")
                    mark.setAttribute("Green", "204")
                    mark.setAttribute("Blue", "204")
                }

                "4" -> {
                    mark.setAttribute("Red", "0")
                    mark.setAttribute("Green", "0")
                    mark.setAttribute("Blue", "204")
                }

                "5" -> {
                    mark.setAttribute("Red", "136")
                    mark.setAttribute("Green", "0")
                    mark.setAttribute("Blue", "204")
                }

                "6" -> {
                    mark.setAttribute("Red", "204")
                    mark.setAttribute("Green", "0")
                    mark.setAttribute("Blue", "204")
                }

                "7" -> {
                    mark.setAttribute("Red", "204")
                    mark.setAttribute("Green", "0")
                    mark.setAttribute("Blue", "0")
                }
            }
        }
    }

    // Write the modified XML to a new file
    val transformer = TransformerFactory.newInstance().newTransformer()
//    transformer.setOutputProperty(OutputKeys.METHOD, "html");
    val source = DOMSource(document)
    val result = StreamResult("rainbowcues.xml") //${Path.b args[0]}
    transformer.transform(source, result)
}

//import kotlinx.serialization.*
//import kotlinx.serialization.json.*
//import java.io.File


//@Serializable
//data class PositionMark(val name: String, val type: Int, val start: Double, val num: Int, val red: Int? = null, val green: Int? = null, val blue: Int? = null)
//
//@Serializable
//data class Track(val trackID: Int, val artist: String, val name: String, val totalTime: Int, val averageBpm: Double, val tonality: String, val kind: String, val location: String, val dateModified: String, val positionMarks: List<PositionMark>)
//
//@Serializable
//data class DJPlaylists(val version: String, val createdByApp: String, val createdByVersion: String, val creationPlatform: String, val modificationDate: String, val product: Product, val collection: Collection)
//
//@Serializable
//data class Product(val name: String, val version: String, val company: String)
//
//@Serializable
//data class Collection(val entries: Int, val tracks: List<Track>)

//fun main() {
//    // Deserialize the XML file
//    val serializer = DJPlaylists.serializer()
//    val file = File("path/to/file.xml")
//    val djPlaylists = file.readText().fromXml(serializer)
//
//    // Modify the attributes on the position marks
//    val newTracks = djPlaylists.collection.tracks.map { track ->
//        val newPositionMarks = track.positionMarks.map { mark ->
//            when(mark.num) {
//                1 -> mark.copy(red = 204, green = 136, blue = 0)
//                2 -> mark.copy(red = 0, green = 0, blue = 204)
//                // Add additional cases for other values of "Num"
//                else -> mark
//            }
//        }
//        track.copy(positionMarks = newPositionMarks)
//    }
//    val newDJPlaylists = djPlaylists.copy(collection = djPlaylists.collection.copy(tracks = newTracks))
//
//    // Serialize the modified data to a new XML file
//    val newFile = File("path/to/modified_file.xml")
//    newFile.writeText(newDJPlaylists.toXml(serializer))
//}
