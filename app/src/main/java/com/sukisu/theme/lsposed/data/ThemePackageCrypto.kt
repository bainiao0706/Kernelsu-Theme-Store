package com.sukisu.theme.lsposed.data

import java.io.BufferedInputStream
import java.io.InputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object ThemePackageCrypto {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'K'.code.toByte(), 'T'.code.toByte(), 'H'.code.toByte())
    private const val IV_SIZE = 12
    private const val TAG_BIT_LENGTH = 128

    private val HASH_BYTES = byteArrayOf(
        0x41.toByte(), 0xdc.toByte(), 0x17.toByte(), 0x4e.toByte(), 0x50.toByte(), 0x96.toByte(), 0xb4.toByte(), 0xee.toByte(),
        0x93.toByte(), 0x31.toByte(), 0x1c.toByte(), 0xc8.toByte(), 0x92.toByte(), 0xb1.toByte(), 0x32.toByte(), 0xe2.toByte(),
        0x19.toByte(), 0x61.toByte(), 0x01.toByte(), 0x2b.toByte(), 0x14.toByte(), 0xcf.toByte(), 0x21.toByte(), 0x79.toByte(),
        0x54.toByte(), 0x0f.toByte(), 0x20.toByte(), 0x3c.toByte(), 0xa7.toByte(), 0x2a.toByte(), 0xb9.toByte(), 0xc1.toByte(),
        0xd9.toByte(), 0xcd.toByte(), 0xa5.toByte(), 0x45.toByte(), 0x2e.toByte(), 0x58.toByte(), 0xe6.toByte(), 0xdf.toByte(),
        0x56.toByte(), 0x79.toByte(), 0xa1.toByte(), 0x46.toByte(), 0x4d.toByte(), 0x44.toByte(), 0x0a.toByte(), 0x0a.toByte()
    )

    private val secretKey = SecretKeySpec(HASH_BYTES.copyOfRange(0, 32), "AES")

    fun openPackageStream(rawInput: InputStream): InputStream {
        val buffered = BufferedInputStream(rawInput, 64 * 1024)
        buffered.mark(MAGIC.size + IV_SIZE)
        val header = ByteArray(MAGIC.size)
        val read = buffered.read(header)
        buffered.reset()

        val isEncrypted = read == MAGIC.size && MAGIC.indices.all { header[it] == MAGIC[it] }
        if (!isEncrypted) {
            return buffered
        }

        val fullHeader = ByteArray(MAGIC.size + IV_SIZE)
        var offset = 0
        while (offset < fullHeader.size) {
            val r = buffered.read(fullHeader, offset, fullHeader.size - offset)
            if (r < 0) error("Invalid theme package: truncated header")
            offset += r
        }
        val iv = fullHeader.copyOfRange(MAGIC.size, MAGIC.size + IV_SIZE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BIT_LENGTH, iv))
        return CipherInputStream(buffered, cipher)
    }

    fun encryptPackage(plainZipBytes: ByteArray): ByteArray {
        val iv = ByteArray(IV_SIZE).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(TAG_BIT_LENGTH, iv))
        val encrypted = cipher.doFinal(plainZipBytes)
        return ByteArray(MAGIC.size + IV_SIZE + encrypted.size).apply {
            System.arraycopy(MAGIC, 0, this, 0, MAGIC.size)
            System.arraycopy(iv, 0, this, MAGIC.size, IV_SIZE)
            System.arraycopy(encrypted, 0, this, MAGIC.size + IV_SIZE, encrypted.size)
        }
    }
}
