package dev.gameassistant.gameshook

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * 直接解析游戏助手 APK 里的所有 classes*.dex，输出「类名 -> 方法签名集合」。
 * 不做版本号判断：混淆类名随版本变化时，靠方法签名在整包 dex 里找同功能的类。
 */
object DexScan {

    data class Sig(val name: String, val args: Int, val ret: String)

    private fun retMatches(rule: String, actual: String): Boolean = when (rule) {
        "L" -> actual.startsWith("L")
        "[" -> actual.startsWith("[")
        else -> actual == rule
    }

    /** 解析 APK 内所有 dex，返回 类描述符 -> 方法签名集合。 */
    fun scanApk(apkPath: String): Map<String, Set<Sig>> {
        val result = HashMap<String, MutableSet<Sig>>()
        try {
            ZipFile(apkPath).use { zip ->
                for (entry in zip.entries()) {
                    if (!entry.name.endsWith(".dex")) continue
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    try {
                        parseDex(java.nio.ByteBuffer.wrap(bytes), result)
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return result
    }

    private fun uleb(buf: ByteBuffer, start: Int): Pair<Int, Int> {
        var i = start
        var value = 0
        var shift = 0
        while (true) {
            val b = buf.get(i).toInt() and 0xff
            i++
            value = value or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        return value to i
    }

    private fun cstr(buf: ByteBuffer, off: Int): String {
        val out = ByteArrayOutputStream()
        var i = off
        while (i < buf.capacity()) {
            val b = buf.get(i)
            if (b == 0.toByte()) break
            out.write(b.toInt() and 0xff)
            i++
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun parseDex(buf0: ByteBuffer, out: MutableMap<String, MutableSet<Sig>>) {
        val buf = buf0.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 0x70) return
        val stringIdsSize = buf.getInt(0x38)
        val stringIdsOff = buf.getInt(0x3c)
        val typeIdsSize = buf.getInt(0x40)
        val typeIdsOff = buf.getInt(0x44)
        val protoIdsSize = buf.getInt(0x48)
        val protoIdsOff = buf.getInt(0x4c)
        val methodIdsSize = buf.getInt(0x58)
        val methodIdsOff = buf.getInt(0x5c)
        val classDefsSize = buf.getInt(0x60)
        val classDefsOff = buf.getInt(0x64)

        val strings = HashMap<Int, String>()
        fun str(idx: Int): String {
            if (idx < 0 || idx >= stringIdsSize) return ""
            return strings.getOrPut(idx) {
                try {
                    val dataOff = buf.getInt(stringIdsOff + 4 * idx)
                    val (_, p) = uleb(buf, dataOff)
                    cstr(buf, p)
                } catch (_: Throwable) {
                    ""
                }
            }
        }
        val types = HashMap<Int, String>()
        fun type(idx: Int): String {
            if (idx < 0 || idx >= typeIdsSize) return ""
            return types.getOrPut(idx) {
                str(buf.getInt(typeIdsOff + 4 * idx))
            }
        }
        val protos = HashMap<Int, Pair<String, Int>>()
        fun proto(idx: Int): Pair<String, Int> {
            if (idx < 0 || idx >= protoIdsSize) return "" to 0
            return protos.getOrPut(idx) {
                try {
                    val base = protoIdsOff + 12 * idx
                    val retIdx = buf.getInt(base + 4)
                    val paramsOff = buf.getInt(base + 8)
                    val args = if (paramsOff == 0) 0 else buf.getInt(paramsOff)
                    type(retIdx) to args
                } catch (_: Throwable) {
                    "" to 0
                }
            }
        }
        fun methodAt(idx: Int): Triple<String, String, Int>? {
            if (idx < 0 || idx >= methodIdsSize) return null
            return try {
                val base = methodIdsOff + 8 * idx
                val protoIdx = buf.getShort(base + 2).toInt() and 0xffff
                val nameIdx = buf.getInt(base + 4)
                val (ret, args) = proto(protoIdx)
                Triple(str(nameIdx), ret, args)
            } catch (_: Throwable) {
                null
            }
        }

        for (i in 0 until classDefsSize) {
            try {
                val base = classDefsOff + 32 * i
                val classIdx = buf.getInt(base)
                val classDataOff = buf.getInt(base + 24)
                val className = type(classIdx)
                if (className.isEmpty()) continue
                if (classDataOff == 0) continue
                var p = classDataOff
                var v: Int
                val (staticFields, p1) = uleb(buf, p); p = p1
                val (instanceFields, p2) = uleb(buf, p); p = p2
                val (directMethods, p3) = uleb(buf, p); p = p3
                val (virtualMethods, p4) = uleb(buf, p); p = p4
                repeat(staticFields + instanceFields) {
                    val (_, q1) = uleb(buf, p); p = q1   // field_idx_diff
                    val (_, q2) = uleb(buf, p); p = q2   // access_flags
                }
                val set = out.getOrPut(className) { HashSet() }
                for (count in listOf(directMethods, virtualMethods)) {
                    var methodIdx = 0
                    repeat(count) {
                        val (diff, q1) = uleb(buf, p); p = q1
                        methodIdx += diff
                        val (_, q2) = uleb(buf, p); p = q2      // access_flags
                        val (_, q3) = uleb(buf, p); p = q3      // code_off
                        if (methodIdx < methodIdsSize) {
                            methodAt(methodIdx)?.let { (n, r, a) ->
                                if (n != "<init>" && n != "<clinit>" && n.isNotEmpty()) {
                                    set.add(Sig(n, a, r))
                                }
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    /** 规则 "name/argc/ret"：ret 可用 Z I V F J L [ L<desc> 等，L 表示任意对象。 */
    private fun parseRule(rule: String): Sig {
        // 注意：返回类型可能含 '/'（Ljava/lang/String;），必须 limit=3
        val parts = rule.split("/", limit = 3)
        return Sig(parts[0], parts[1].toInt(), parts.getOrElse(2) { "L" })
    }

    /** 扫描 dex 代码里引用的字符串字面量，找出引用任一标记的类。 */
    fun findClassesWithStringAny(apkPath: String, markers: List<String>): Set<String> {
        val out = HashSet<String>()
        try {
            ZipFile(apkPath).use { zip ->
                for (entry in zip.entries()) {
                    if (!entry.name.endsWith(".dex")) continue
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    try {
                        findStringsInDexAny(java.nio.ByteBuffer.wrap(bytes), markers, out)
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    private fun findStringsInDexAny(buf0: ByteBuffer, markers: List<String>, out: MutableSet<String>) {
        val buf = buf0.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 0x70) return
        val stringIdsSize = buf.getInt(0x38)
        val stringIdsOff = buf.getInt(0x3c)
        val typeIdsSize = buf.getInt(0x40)
        val typeIdsOff = buf.getInt(0x44)
        val methodIdsSize = buf.getInt(0x58)
        val methodIdsOff = buf.getInt(0x5c)
        val classDefsSize = buf.getInt(0x60)
        val classDefsOff = buf.getInt(0x64)
        val want = markers.toHashSet()
        val strings = HashMap<Int, String>()
        fun str(idx: Int): String {
            if (idx < 0 || idx >= stringIdsSize) return ""
            return strings.getOrPut(idx) {
                try {
                    val dataOff = buf.getInt(stringIdsOff + 4 * idx)
                    val (_, p) = uleb(buf, dataOff)
                    strAt(buf, p)
                } catch (_: Throwable) {
                    ""
                }
            }
        }
        val types = HashMap<Int, String>()
        fun type(idx: Int): String {
            if (idx < 0 || idx >= typeIdsSize) return ""
            return types.getOrPut(idx) {
                try { str(buf.getInt(typeIdsOff + 4 * idx)) } catch (_: Throwable) { "" }
            }
        }
        val hitStringIdx = HashSet<Int>()
        for (i in 0 until stringIdsSize) {
            try {
                val sv = str(i)
                if (want.any { sv.contains(it) }) hitStringIdx.add(i)
            } catch (_: Throwable) { }
        }
        if (hitStringIdx.isEmpty()) return
        for (i in 0 until classDefsSize) {
            try {
                val base = classDefsOff + 32 * i
                val classIdx = buf.getInt(base)
                val classDataOff = buf.getInt(base + 24)
                if (classDataOff == 0) continue
                val className = type(classIdx)
                var p = classDataOff
                val (staticFields, p1) = uleb(buf, p); p = p1
                val (instanceFields, p2) = uleb(buf, p); p = p2
                val (directMethods, p3) = uleb(buf, p); p = p3
                val (virtualMethods, p4) = uleb(buf, p); p = p4
                repeat(staticFields + instanceFields) {
                    val (_, q1) = uleb(buf, p); p = q1
                    val (_, q2) = uleb(buf, p); p = q2
                }
                var found = false
                for (count in listOf(directMethods, virtualMethods)) {
                    var methodIdx = 0
                    repeat(count) {
                        val (diff, q1) = uleb(buf, p); p = q1
                        methodIdx += diff
                        val (_, q2) = uleb(buf, p); p = q2
                        val (codeOff, q3) = uleb(buf, p); p = q3
                        if (!found && codeOff > 0 && methodIdx < methodIdsSize) {
                            try {
                                val insnsSize = buf.getInt(codeOff + 12)
                                var q = codeOff + 16
                                val end = q + insnsSize * 2
                                while (q + 2 <= end && q + 2 <= buf.capacity()) {
                                    val unit = buf.getShort(q).toInt() and 0xffff
                                    val op = unit and 0xff
                                    if (op == 0x1a) {
                                        val idx = buf.getShort(q + 2).toInt() and 0xffff
                                        if (idx in hitStringIdx) { found = true; break }
                                        q += 4
                                    } else if (op == 0x1b) {
                                        val idx = buf.getInt(q + 2)
                                        if (idx in hitStringIdx) { found = true; break }
                                        q += 6
                                    } else {
                                        q += 2
                                    }
                                }
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
                if (found) out.add(className.substring(1, className.length - 1).replace('/', '.'))
            } catch (_: Throwable) {
            }
        }
    }

    /** 扫描 dex 代码里引用的字符串字面量，找出包含指定标记的类。 */
    fun findClassesWithString(apkPath: String, marker: String): Set<String> {
        val out = HashSet<String>()
        try {
            ZipFile(apkPath).use { zip ->
                for (entry in zip.entries()) {
                    if (!entry.name.endsWith(".dex")) continue
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    try {
                        findStringsInDex(java.nio.ByteBuffer.wrap(bytes), marker, out)
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    private fun uleb2(buf: ByteBuffer, start: Int): Pair<Int, Int> {
        var i = start
        var value = 0
        var shift = 0
        while (true) {
            val b = buf.get(i).toInt() and 0xff
            i++
            value = value or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        return value to i
    }

    private fun strAt(buf: ByteBuffer, off: Int): String {
        val o = ByteArrayOutputStream()
        var i = off
        while (i < buf.capacity()) {
            val b = buf.get(i)
            if (b == 0.toByte()) break
            o.write(b.toInt() and 0xff)
            i++
        }
        return String(o.toByteArray(), Charsets.UTF_8)
    }

    private fun findStringsInDex(buf0: ByteBuffer, marker: String, out: MutableSet<String>) {
        val buf = buf0.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 0x70) return
        val stringIdsSize = buf.getInt(0x38)
        val stringIdsOff = buf.getInt(0x3c)
        val typeIdsSize = buf.getInt(0x40)
        val typeIdsOff = buf.getInt(0x44)
        val methodIdsSize = buf.getInt(0x58)
        val methodIdsOff = buf.getInt(0x5c)
        val classDefsSize = buf.getInt(0x60)
        val classDefsOff = buf.getInt(0x64)
        val strings = HashMap<Int, String>()
        fun str(idx: Int): String {
            if (idx < 0 || idx >= stringIdsSize) return ""
            return strings.getOrPut(idx) {
                try {
                    val dataOff = buf.getInt(stringIdsOff + 4 * idx)
                    val (_, p) = uleb(buf, dataOff)
                    strAt(buf, p)
                } catch (_: Throwable) {
                    ""
                }
            }
        }
        val types = HashMap<Int, String>()
        fun type(idx: Int): String {
            if (idx < 0 || idx >= typeIdsSize) return ""
            return types.getOrPut(idx) {
                try { str(buf.getInt(typeIdsOff + 4 * idx)) } catch (_: Throwable) { "" }
            }
        }
        val hitStringIdx = HashSet<Int>()
        for (i in 0 until stringIdsSize) {
            try {
                if (str(i).contains(marker)) hitStringIdx.add(i)
            } catch (_: Throwable) { }
        }
        if (hitStringIdx.isEmpty()) return
        for (i in 0 until classDefsSize) {
            try {
                val base = classDefsOff + 32 * i
                val classIdx = buf.getInt(base)
                val classDataOff = buf.getInt(base + 24)
                if (classDataOff == 0) continue
                val className = type(classIdx)
                var p = classDataOff
                val (staticFields, p1) = uleb(buf, p); p = p1
                val (instanceFields, p2) = uleb(buf, p); p = p2
                val (directMethods, p3) = uleb(buf, p); p = p3
                val (virtualMethods, p4) = uleb(buf, p); p = p4
                repeat(staticFields + instanceFields) {
                    val (_, q1) = uleb(buf, p); p = q1
                    val (_, q2) = uleb(buf, p); p = q2
                }
                var found = false
                for (count in listOf(directMethods, virtualMethods)) {
                    var methodIdx = 0
                    repeat(count) {
                        val (diff, q1) = uleb(buf, p); p = q1
                        methodIdx += diff
                        val (_, q2) = uleb(buf, p); p = q2
                        val (codeOff, q3) = uleb(buf, p); p = q3
                        if (!found && codeOff > 0 && methodIdx < methodIdsSize) {
                            try {
                                // code_item: registers(2) ins(2) outs(2) tries(2) debug(4) insns_size(4)
                                val insnsSize = buf.getInt(codeOff + 12)
                                var q = codeOff + 16
                                val end = q + insnsSize * 2
                                while (q + 2 <= end && q + 2 <= buf.capacity()) {
                                    val unit = buf.getShort(q).toInt() and 0xffff
                                    val op = unit and 0xff
                                    if (op == 0x1a) {
                                        val idx = buf.getShort(q + 2).toInt() and 0xffff
                                        if (idx in hitStringIdx) { found = true; break }
                                        q += 4
                                    } else if (op == 0x1b) {
                                        val idx = buf.getInt(q + 2)
                                        if (idx in hitStringIdx) { found = true; break }
                                        q += 6
                                    } else {
                                        q += 2
                                    }
                                }
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
                if (found) out.add(className.substring(1, className.length - 1).replace('/', '.'))
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * 在扫描结果里找满足任一候选签名组的类。
     * 返回 类名 -> 命中第几个候选组（variant），没找到返回 null。
     */
    fun matchRoles(
        all: Map<String, Set<Sig>>,
        roleAlts: Map<String, List<List<String>>>,
        candidatesOf: Map<String, List<String>> = emptyMap(),
    ): Pair<Map<String, String>, Map<String, Int>> {
        // 先把 Sig 规则缓存为 (name,args,ret) 便于比较
        fun matches(clsName: String, alt: List<String>): Boolean {
            val sigs = all[clsName] ?: return false
            return alt.all { rule ->
                val target = parseRule(rule)
                sigs.any { s ->
                    s.name == target.name && s.args == target.args &&
                        retMatches(target.ret, s.ret)
                }
            }
        }

        val resolved = HashMap<String, String>()
        val variant = HashMap<String, Int>()
        fun simpleName(cls: String): String {
            var desc = cls
            if (desc.startsWith("L") && desc.endsWith(";")) {
                desc = desc.substring(1, desc.length - 1)
            }
            return desc.substringAfterLast('/')
        }
        for ((role, alts) in roleAlts) {
            val cands = candidatesOf[role] ?: emptyList()
            // 第一轮：全量类按方法签名找；混淆短名在不同版本会变，所以不按名字过滤
            val hits = ArrayList<Pair<String, Int>>()
            for (cls in all.keys) {
                if (cls.startsWith("Landroid/") || cls.startsWith("Ljava/") ||
                    cls.startsWith("Lkotlin/") || cls.startsWith("Lkotlinx/") ||
                    cls.startsWith("Landroidx/")) continue
                for ((idx, alt) in alts.withIndex()) {
                    if (matches(cls, alt)) {
                        hits.add(cls to idx)
                        break
                    }
                }
            }
            var found: String? = null
            var foundVar = 0
            if (hits.size == 1) {
                found = hits[0].first
                foundVar = hits[0].second
            } else if (hits.isNotEmpty()) {
                // 多命中：混淆类通常在默认包（类名里没有 '/'），先按这个过滤
                val topLevel = hits.filter { !it.first.substring(1, it.first.length - 1).contains('/') }
                val narrowed = when {
                    topLevel.size == 1 -> topLevel
                    cands.isNotEmpty() -> hits.filter { simpleName(it.first) in cands }
                    else -> emptyList()
                }
                if (narrowed.size == 1) {
                    found = narrowed[0].first
                    foundVar = narrowed[0].second
                }
            }
            if (found != null) {
                resolved[role] = found.substring(1, found.length - 1).replace('/', '.')
                variant[role] = foundVar
            }
        }
        return resolved to variant
    }
}
