package cn.amakanotwo.qihe

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ChapterPack(
    val number: Int,
    val id: String,
    val title: String,
    val file: String,
    val bytes: Long,
    val minutes: Int,
    val scenes: Int,
    val dialogues: Int,
)

data class InstalledPack(
    val id: String,
    val name: String,
    val bytes: Long,
    val files: Int,
)

data class PackFile(val path: String, val data: ByteArray)
data class PackChunk(val path: String, val data: ByteArray, val append: Boolean, val end: Boolean)
data class ParsedPack(val metadata: JSONObject, val files: List<PackFile>, val byteCount: Int)

object BandProtocol {
    const val PACKAGE_NAME = "cn.amakanotwo.qihe"
    const val SAVE_PROTOCOL = 1
    const val PACK_PROTOCOL = 3
    const val CHUNK_BYTES = 4 * 1024
    private const val MAX_PACK_BYTES = 20_000_000

    fun newRequestId(prefix: String): String = "$prefix-${System.currentTimeMillis()}-${Thread.currentThread().id}"

    fun packs(context: Context): List<ChapterPack> {
        val library = File(context.filesDir, "library")
        val indexFile = File(library, "index.json")
        if (!indexFile.isFile) return emptyList()
        return parsePacks(indexFile)
    }

    fun readPack(context: Context, pack: ChapterPack): ParsedPack {
        val library = File(context.filesDir, "library")
        val importedFile = File(library, pack.file)
        require(importedFile.isFile) { "章节包文件缺失：${pack.file}" }
        return readPack(importedFile.inputStream(), pack)
    }

    private fun readPack(input: InputStream, pack: ChapterPack): ParsedPack {
        val files = mutableListOf<PackFile>()
        var byteCount = 0
        var metadata: JSONObject? = null

        ZipInputStream(input).use { archive ->
            while (true) {
                val entry = archive.nextEntry ?: break
                if (entry.isDirectory) continue
                val path = entry.name.replace('\\', '/')
                require(isSafePath(path)) { "章节包包含无效路径" }

                val content = readBounded(archive, MAX_PACK_BYTES - byteCount)
                if (content.isEmpty() && path != "pack.txt") continue
                byteCount += content.size
                require(byteCount <= MAX_PACK_BYTES) { "章节包解压后超过 20 MB" }

                if (path == "pack.txt") {
                    metadata = JSONObject(String(content, Charsets.UTF_8))
                }
                files += PackFile(path, content)
                archive.closeEntry()
            }
        }

        val manifest = requireNotNull(metadata) { "章节包缺少 pack.txt" }
        require(manifest.optString("packId").isNotBlank()) { "章节包缺少 packId" }
        require(manifest.optInt("chapterNumber") > 0) { "章节包缺少章节编号" }
        require(manifest.optString("chapterName").isNotBlank()) { "章节包缺少章节名称" }
        require(files.isNotEmpty()) { "章节包没有可传输的文件" }
        return ParsedPack(manifest, files, byteCount)
    }

    fun importLibrary(input: InputStream, filesDir: File): List<ChapterPack> {
        val staging = File(filesDir, "library-import-${UUID.randomUUID()}")
        require(staging.mkdirs()) { "无法创建资源包导入目录" }
        var totalBytes = 0L
        try {
            ZipInputStream(input).use { archive ->
                while (true) {
                    val entry = archive.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val path = entry.name.replace('\\', '/')
                    require(path == "index.json" || Regex("p[0-9]{2}\\.pack").matches(path)) {
                        "ZIP 中包含无法导入的文件"
                    }
                    val target = File(staging, path)
                    require(target.canonicalPath.startsWith(staging.canonicalPath + File.separator)) {
                        "ZIP 中包含无效路径"
                    }
                    require(target.parentFile?.mkdirs() == true || target.parentFile?.isDirectory == true) {
                        "无法创建资源包目录"
                    }
                    target.outputStream().buffered().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val count = archive.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            require(totalBytes <= 80_000_000) { "导入文件超过 80 MB" }
                            output.write(buffer, 0, count)
                        }
                    }
                    archive.closeEntry()
                }
            }

            val imported = parsePacks(File(staging, "index.json"))
            require(imported.isNotEmpty()) { "ZIP 中没有可导入的章节" }
            imported.forEach { pack ->
                val file = File(staging, pack.file)
                require(file.isFile && file.length() <= MAX_PACK_BYTES) { "缺少章节包：${pack.file}" }
                val parsed = readPack(file.inputStream(), pack)
                require(parsed.metadata.optString("packId") == pack.id) { "章节包清单与内容不匹配：${pack.title}" }
            }

            val destination = File(filesDir, "library")
            val backup = File(filesDir, "library-backup-${UUID.randomUUID()}")
            if (destination.exists()) require(destination.renameTo(backup)) { "无法暂存已有资源包" }
            if (!staging.renameTo(destination)) {
                if (backup.exists()) backup.renameTo(destination)
                error("无法保存导入的资源包")
            }
            backup.deleteRecursively()
            return imported
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw error
        }
    }

    private fun parsePacks(indexFile: File): List<ChapterPack> {
        require(indexFile.isFile) { "ZIP 中缺少 index.json" }
        val entries = JSONObject(indexFile.readText()).getJSONArray("packs")
        val packs = (0 until entries.length()).map { position ->
            val pack = entries.getJSONObject(position)
            val file = pack.getString("file")
            require(Regex("p[0-9]{2}\\.pack").matches(file)) { "资源包清单包含无效文件名" }
            ChapterPack(
                number = pack.getInt("number"),
                id = pack.getString("id"),
                title = pack.getString("title"),
                file = file,
                bytes = pack.getLong("bytes"),
                minutes = pack.getInt("minutes"),
                scenes = pack.getInt("scenes"),
                dialogues = pack.getInt("dialogues"),
            )
        }
        require(packs.map { it.file }.distinct().size == packs.size) { "资源包清单包含重复文件" }
        require(packs.map { it.number }.distinct().size == packs.size) { "资源包清单包含重复章节编号" }
        require(packs.map { it.id }.distinct().size == packs.size) { "资源包清单包含重复章节标识" }
        return packs.sortedBy { it.number }
    }

    fun chunks(files: List<PackFile>, chunkBytes: Int = CHUNK_BYTES): List<PackChunk> {
        require(chunkBytes in 1024..CHUNK_BYTES)
        return files.flatMap { file ->
            val pieces = file.data.asList().chunked(chunkBytes)
            pieces.mapIndexed { index, bytes ->
                PackChunk(
                    path = file.path,
                    data = ByteArray(bytes.size) { bytes[it] },
                    append = index > 0,
                    end = index == pieces.lastIndex,
                )
            }
        }
    }

    fun begin(
        requestId: String,
        pack: ChapterPack,
        parsed: ParsedPack,
        chunks: List<PackChunk>,
        syncProtocol: Int,
    ): JSONObject = JSONObject()
        .put("type", "amakano.files.begin")
        .put("requestId", requestId)
        .put("name", pack.title)
        .put("packId", parsed.metadata.getString("packId"))
        .put("chapterNumber", parsed.metadata.getInt("chapterNumber"))
        .put("chapterName", parsed.metadata.getString("chapterName"))
        .put("files", parsed.files.size)
        .put("fileCountProtocol", 1)
        .put("bytes", parsed.byteCount)
        .put("chunks", chunks.size)
        .put("chunkBytes", CHUNK_BYTES)
        .put("window", 1)
        .put("mode", "steady")
        .put("ackEvery", 1)
        .put("ackMs", 90)
        .put("ack", "batch")
        .put("sync", syncProtocol.coerceIn(2, PACK_PROTOCOL))

    fun chunk(requestId: String, index: Int, piece: PackChunk): JSONObject = JSONObject()
        .put("type", "amakano.files.chunk")
        .put("requestId", requestId)
        .put("index", index)
        .put("path", piece.path)
        .put("append", piece.append)
        .put("end", piece.end)
        .put("data", Base64.getEncoder().encodeToString(piece.data))

    fun resumeIndex(
        chunks: List<PackChunk>,
        resumeBytes: Int,
        resumePath: String,
        fallbackIndex: Int,
    ): Int {
        if (resumeBytes > 0) {
            var completed = 0
            chunks.forEachIndexed { index, chunk ->
                if (completed >= resumeBytes && !chunk.append) return index
                completed += chunk.data.size
            }
            return chunks.size
        }
        if (resumePath.isNotEmpty()) {
            val pathIndex = chunks.indexOfFirst { it.path == resumePath && !it.append }
            if (pathIndex >= 0) return pathIndex
        }
        return fallbackIndex.coerceIn(0, chunks.size)
    }

    fun saveEnvelope(autoSave: JSONObject?, saves: JSONArray, exportedAt: Long): JSONObject = JSONObject()
        .put("format", "amakano2-saves")
        .put("save_version", 1)
        .put("protocol", SAVE_PROTOCOL)
        .put("exported_at", exportedAt)
        .put("app_version", "4.6.12")
        .put("version_code", 1)
        .put("auto_save", autoSave)
        .put("slots", saves)

    private fun isSafePath(path: String): Boolean =
        path.isNotBlank() && !path.startsWith('/') && path.split('/').none { it == ".." || it.isEmpty() }

    private fun readBounded(input: ZipInputStream, remaining: Int): ByteArray {
        require(remaining >= 0) { "章节包解压后超过 20 MB" }
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= remaining) { "章节包解压后超过 20 MB" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
