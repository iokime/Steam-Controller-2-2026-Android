package io.github.iokime.padorbit.controller

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.view.InputDevice
import io.github.iokime.padorbit.R
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.nio.ByteBuffer
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val LOOPBACK = "127.0.0.1"
private const val ALIAS = "padorbit.adb.wrap"

internal fun String.asPort() = toIntOrNull()?.takeIf { it in 1024..65535 }

// Conscrypt needs an RSA client credential. Keep the identity local to this installation,
// encrypted under a non-exportable key. Never persist the pairing code.
private object Identity {
    @Synchronized
    fun load(context: Context): Pair<PrivateKey, Certificate> {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val wrappingKey = store.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator
            .getInstance("AES", "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
            }.generateKey()
        val file = AtomicFile(File(context.noBackupFilesDir, "pad.identity"))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val factory = CertificateFactory.getInstance("X.509")
        if (file.baseFile.exists()) {
            val data = file.readFully()
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(128, data, 0, 12))
            val plain = cipher.doFinal(data, 12, data.size - 12)
            try {
                val size = ByteBuffer.wrap(plain).int
                val cert = factory.generateCertificate(plain.inputStream(4, size))
                val keySpec = PKCS8EncodedKeySpec(plain.copyOfRange(4 + size, plain.size))
                return KeyFactory.getInstance("RSA").generatePrivate(keySpec) to cert
            } finally {
                plain.fill(0)
            }
        }
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val owner = X500Name("CN=PadOrbit")
        val now = System.currentTimeMillis()
        val der = JcaX509v3CertificateBuilder(owner, BigInteger.valueOf(now), Date(now - 86400000),
            Date(now + 315576000000L), owner, keys.public)
            .build(JcaContentSignerBuilder("SHA256withRSA").build(keys.private)).encoded
        val certificate = factory.generateCertificate(der.inputStream())
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
        check(cipher.iv.size == 12)
        val encrypted = cipher.doFinal(ByteBuffer.allocate(4).putInt(der.size).array() + der + keys.private.encoded)
        val out = file.startWrite()
        try {
            out.write(cipher.iv)
            out.write(encrypted)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        return keys.private to certificate
    }
}

internal class LocalAdb(context: Context) : AbsAdbConnectionManager(), MouseConnection {
    private val identity = Identity.load(context)
    private val manager = context.getSystemService(InputManager::class.java)!!
    private var stream: AdbStream? = null
    private var lockStream: AdbStream? = null
    private val apk = context.applicationInfo.sourceDir
    var padId: Int? = null
        private set

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(6, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
    }

    override fun getPrivateKey() = identity.first
    override fun getCertificate() = identity.second
    override fun getDeviceName() = "PadOrbit"

    fun answers(port: Int): Boolean = connect(LOOPBACK, port)

    fun pairHere(port: Int, code: String): Boolean {
        require(port in 1024..65535 && code.matches(Regex("[0-9]{6}")))
        return pair(LOOPBACK, port, code)
    }

    suspend fun start(port: Int, registration: String) {
        require(port in 1024..65535)
        if (!runInterruptible { connect(LOOPBACK, port) }) throw PadError(R.string.pad_adb_error)
        val old = manager.inputDeviceIds.toSet()
        // Raw stdin, no PTY or shell interpolation. EOF removes this device.
        stream = runInterruptible { openStream("exec:/system/bin/uinput -") }
        send(registration)
        // AYN's com.odin.mapping grabs a new pad and replaces it with a copy that keeps the name
        // but carries AYN's vendor/product IDs, so match on name and wait for the copy to settle.
        fun added() = manager.inputDeviceIds.filterNot(old::contains).mapNotNull(manager::getInputDevice)
            .filter {
                it.name == Uinput.NAME && it.supportsSource(InputDevice.SOURCE_GAMEPAD) &&
                    it.supportsSource(InputDevice.SOURCE_JOYSTICK)
            }
        withTimeoutOrNull(5000L) {
            while (padId == null) {
                delay(100)
                if (stream?.isClosed != false) throw PadError(R.string.pad_registration_error)
                if (added().isNotEmpty()) {
                    delay(1000)
                    padId = added().maxByOrNull { it.id }?.id
                }
            }
        } ?: throw PadError(R.string.pad_registration_error)
        // Hold the built-in controls while this pad is live. Failing to do so must not stop the pad.
        lockStream = runCatching {
            openStream("exec:CLASSPATH='$apk' app_process /system/bin " +
                "io.github.iokime.padorbit.controller.BuiltinLock >/dev/null 2>&1")
        }.getOrNull()
    }

    fun alive() = isConnected && stream?.isClosed == false &&
        padId?.let { manager.getInputDevice(it)?.name } == Uinput.NAME

    // Independent stdin on the same local ADB connection. Closing it leaves the Xbox device intact.
    override suspend fun withMouse(ready: suspend (write: suspend (String) -> Unit) -> Unit) {
        val old = manager.inputDeviceIds.toSet()
        runInterruptible { openStream("exec:/system/bin/uinput -") }.use { mouse ->
            write(mouse, TrackpadMouse.REGISTER)
            val registered = withTimeoutOrNull(5000L) {
                do {
                    delay(100)
                    check(!mouse.isClosed)
                    val found = manager.inputDeviceIds.filterNot(old::contains)
                        .mapNotNull(manager::getInputDevice).any {
                            it.name == TrackpadMouse.NAME && it.supportsSource(InputDevice.SOURCE_MOUSE)
                        }
                } while (!found)
                true
            }
            check(registered == true)
            ready { events -> write(mouse, events) }
        }
    }

    suspend fun send(json: String) = write(checkNotNull(stream), json)

    /** Ask the helper to press a system key. Losing one press must not stop the pad. */
    suspend fun systemKey(command: Char) {
        val helper = lockStream ?: return
        runCatching {
            runInterruptible { helper.openOutputStream().apply { write(command.code); flush() } }
        }
    }

    private suspend fun write(output: AdbStream, json: String) {
        if (json.isEmpty()) return
        val bytes = json.toByteArray()
        runInterruptible {
            output.write(bytes, 0, bytes.size)
            output.flush()
        }
    }

    override fun close() {
        runCatching { lockStream?.close() }
        runCatching { stream?.close() }
        disconnect()
    }
}
