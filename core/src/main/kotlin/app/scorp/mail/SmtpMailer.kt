package app.scorp.mail

import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import kotlinx.serialization.Serializable
import java.util.Properties

@Serializable
enum class MailSecurity { STARTTLS, SSL, NONE }

@Serializable
data class MailConfig(
    val host: String = "",
    val port: Int = 587,
    val username: String = "",
    val fromAddress: String = "",
    val security: MailSecurity = MailSecurity.STARTTLS,
    val enabled: Boolean = false,
) {
    fun isUsable(): Boolean =
        enabled && host.isNotBlank() && port in 1..65535 && username.isNotBlank() && fromAddress.isNotBlank()

    /** Gmail and most providers want the full address here, not a display name. */
    fun usernameLooksLikeAddress(): Boolean = ADDRESS.matches(username.trim())

    fun fromLooksLikeAddress(): Boolean = ADDRESS.matches(fromAddress.trim())

    companion object {
        private val ADDRESS = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]{2,}$""")
    }
}

class MailException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Sends mail through the user's own SMTP account.
 *
 * There is no Scorp mail server: the credentials belong to the person using the
 * app, they are encrypted on their machine, and nothing is routed through us.
 * The trade-off is that a desktop app cannot hide a shared secret, which is why
 * we never ship one.
 */
class SmtpMailer {

    fun send(config: MailConfig, password: String, to: String, subject: String, body: String) {
        if (!config.isUsable()) throw MailException("Email is not configured yet.")

        try {
            deliver(config, password, to, subject, body)
        } catch (first: MailException) {
            val text = (first.message ?: "").lowercase()
            val refusedPlainAuth = text.contains("530") || text.contains("starttls")
            if (config.security == MailSecurity.STARTTLS && refusedPlainAuth) {
                // Gmail answers 530 when it will not take credentials before
                // TLS. Port 465 with implicit TLS is the same mailbox, so try
                // it once before handing the user something to debug.
                deliver(config.copy(port = 465, security = MailSecurity.SSL), password, to, subject, body)
            } else {
                throw first
            }
        }
    }

    private fun deliver(config: MailConfig, password: String, to: String, subject: String, body: String) {
        val props = Properties().apply {
            put("mail.smtp.host", config.host)
            put("mail.smtp.port", config.port.toString())
            put("mail.smtp.auth", "true")
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "15000")
            put("mail.smtp.writetimeout", "15000")
            when (config.security) {
                MailSecurity.STARTTLS -> {
                    put("mail.smtp.starttls.enable", "true")
                    put("mail.smtp.starttls.required", "true")
                }
                MailSecurity.SSL -> put("mail.smtp.ssl.enable", "true")
                MailSecurity.NONE -> Unit
            }
        }

        val session = Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication =
                    PasswordAuthentication(config.username, password)
            },
        )

        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(config.fromAddress))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to))
            setSubject(subject, "UTF-8")
            setText(body, "UTF-8")
        }

        try {
            Transport.send(message)
        } catch (e: Exception) {
            throw MailException(friendly(e), e)
        }
    }

    private fun friendly(error: Throwable): String {
        val text = (error.message ?: "").lowercase()
        return when {
            text.contains("530") || text.contains("starttls") ->
                "The server refused credentials before encryption. Choose SSL with port 465."
            text.contains("authentication") || text.contains("535") ->
                "The mail server rejected the username or password."
            text.contains("unknown host") || text.contains("connect") ->
                "Could not reach the mail server. Check the host and port."
            text.contains("timeout") ->
                "The mail server did not answer in time."
            text.contains("certificate") || text.contains("ssl") ->
                "The mail server's certificate was not accepted. Try the other security mode."
            else -> error.message ?: "Sending the code failed."
        }
    }
}
