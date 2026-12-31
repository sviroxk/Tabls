package kg.tabls

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    private const val HEADER="TABLS-AES-GCM-1."
    private const val ROUNDS=600000
    private val random=SecureRandom()

    fun protected(text:String)=text.startsWith(HEADER)

    private fun transform(mode:Int,password:CharArray,salt:ByteArray,nonce:ByteArray,input:ByteArray):ByteArray {
        val spec=PBEKeySpec(password,salt,ROUNDS,256)
        val bytes=try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally { spec.clearPassword() }
        try {
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode,SecretKeySpec(bytes,"AES"),GCMParameterSpec(128,nonce))
            cipher.updateAAD(HEADER.toByteArray())
            return cipher.doFinal(input)
        } finally {bytes.fill(0)}
    }

    fun encrypt(text:String,password:CharArray):String {
        require(password.size>=8)
        val salt=ByteArray(16).also(random::nextBytes)
        val nonce=ByteArray(12).also(random::nextBytes)
        val output=transform(Cipher.ENCRYPT_MODE,password,salt,nonce,text.toByteArray())
        return HEADER+Base64.getEncoder().encodeToString(salt+nonce+output)
    }

    fun decrypt(text:String,password:CharArray):String {
        require(protected(text))
        val data=Base64.getDecoder().decode(text.removePrefix(HEADER))
        require(data.size>=44)
        return transform(Cipher.DECRYPT_MODE,password,data.copyOfRange(0,16),
            data.copyOfRange(16,28),data.copyOfRange(28,data.size)).decodeToString()
    }
}
