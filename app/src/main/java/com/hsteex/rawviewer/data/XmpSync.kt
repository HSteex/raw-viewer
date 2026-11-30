package com.hsteex.rawviewer.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Scrive i voti sulla SD come file XMP accanto alle foto, nel formato che legge Lightroom
 * ("DSCF5012.xmp" accanto a "DSCF5012.RAF"):
 * - stelle → xmp:Rating; ✗ → xmp:Rating = -1 (in Lightroom: rifiutata)
 * - ✓ → etichetta colore [PICK_LABEL] + parola chiave [PICK_KEYWORD] (Lightroom non legge le bandierine dall'XMP)
 * - tag → parole chiave (dc:subject)
 *
 * Sicurezza: non cancella mai niente e non sovrascrive un .xmp che non ha scritto lui
 * (potrebbe contenere le modifiche fatte in Lightroom): quei file vengono saltati e contati.
 */
class XmpSync(private val context: Context, private val db: Db) {

    data class Result(val written: Int, val skippedForeign: Int, val failed: Int, val noPermission: Boolean = false)

    private val resolver = context.contentResolver

    /**
     * Scrive i voti in sospeso degli scatti della cartella aperta. Gli altri restano in sospeso
     * finché non si riapre la loro cartella.
     */
    fun sync(tree: Uri, shots: List<Shot>, ratings: Map<String, Rating>, extras: Scanner.Extras): Result {
        if (!canWrite(tree)) return Result(0, 0, 0, noPermission = true)
        val pending = db.pendingXmp()
        if (pending.isEmpty()) return Result(0, 0, 0)
        val byKey = shots.associateBy { it.key }
        val done = ArrayList<String>()
        var written = 0
        var foreign = 0
        var failed = 0
        for (key in pending) {
            val shot = byKey[key] ?: continue
            val r = ratings[key] ?: Rating()
            val sk = Scanner.sidecarKey(shot.relDir, shot.baseName)
            val existing = extras.sidecars[sk]
            try {
                if (existing == null) {
                    // nessun voto e nessun file: non c'è niente da scrivere
                    if (r.isUnrated && r.tags.isEmpty()) { done += key; continue }
                    val dirId = extras.dirs[shot.relDir] ?: run { failed++; null } ?: continue
                    val dir = DocumentsContract.buildDocumentUriUsingTree(tree, dirId)
                    val created = DocumentsContract.createDocument(resolver, dir, "application/octet-stream", shot.baseName + ".xmp")
                        ?: run { failed++; null } ?: continue
                    write(created, r)
                    extras.sidecars[sk] = created
                } else {
                    if (!isOurs(existing)) {
                        foreign++
                        done += key // non si riprova a ogni salvataggio: il file è di un altro programma
                        DebugLog.d(TAG, "${shot.baseName}.xmp esiste già e non è nostro: lasciato com'è")
                        continue
                    }
                    write(existing, r)
                }
                written++
                done += key
            } catch (e: Exception) {
                failed++
                DebugLog.w(TAG, "scrittura ${shot.baseName}.xmp fallita", e)
            }
        }
        db.clearPendingXmp(done)
        DebugLog.d(TAG, "voti sulla SD: $written scritti, $foreign di altri programmi, $failed errori")
        return Result(written, foreign, failed)
    }

    /** Quanti voti di questa cartella aspettano di essere scritti. */
    fun pendingCount(shots: List<Shot>): Int {
        val pending = db.pendingXmp()
        if (pending.isEmpty()) return 0
        return shots.count { it.key in pending }
    }

    fun canWrite(tree: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

    private fun isOurs(uri: Uri): Boolean = runCatching {
        resolver.openInputStream(uri)?.use { String(it.readNBytesCompat(4096), Charsets.UTF_8) }?.contains(MARKER) == true
    }.getOrDefault(false)

    private fun write(uri: Uri, r: Rating) {
        val out = resolver.openOutputStream(uri, "wt") ?: error("SD non scrivibile")
        out.use { it.write(build(r).toByteArray(Charsets.UTF_8)) }
    }

    companion object {
        private const val TAG = "xmp"
        private const val MARKER = "x:xmptk=\"RAW Viewer\""
        /** Nome dell'etichetta verde nel Lightroom italiano. */
        const val PICK_LABEL = "Verde"
        const val PICK_KEYWORD = "Da scaricare"

        fun build(r: Rating): String {
            val rating = if (r.flag == Flag.REJECT) -1 else r.stars
            val keywords = buildList {
                if (r.flag == Flag.PICK) add(PICK_KEYWORD)
                addAll(r.tags.sorted())
            }
            val label = if (r.flag == Flag.PICK) "\n   xmp:Label=\"$PICK_LABEL\"" else ""
            val subject = if (keywords.isEmpty()) "" else buildString {
                append("\n   <dc:subject>\n    <rdf:Bag>\n")
                for (k in keywords) append("     <rdf:li>").append(esc(k)).append("</rdf:li>\n")
                append("    </rdf:Bag>\n   </dc:subject>\n  ")
            }
            val body = if (subject.isEmpty()) "/>" else ">$subject</rdf:Description>"
            return """<?xpacket begin="﻿" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/" $MARKER>
 <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
  <rdf:Description rdf:about=""
   xmlns:xmp="http://ns.adobe.com/xap/1.0/"
   xmlns:dc="http://purl.org/dc/elements/1.1/"
   xmp:Rating="$rating"$label$body
 </rdf:RDF>
</x:xmpmeta>
<?xpacket end="w"?>
"""
        }

        private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    }
}

private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
    val buf = ByteArray(n)
    var read = 0
    while (read < n) {
        val k = read(buf, read, n - read)
        if (k < 0) break
        read += k
    }
    return buf.copyOf(read)
}
