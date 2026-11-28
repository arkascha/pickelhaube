package org.rustygnome.pickelhaube.ui

import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.tr064.AuthenticationException
import org.rustygnome.pickelhaube.tr064.FritzConfig
import org.rustygnome.pickelhaube.tr064.HttpStatusException
import org.rustygnome.pickelhaube.tr064.Tr064Call
import org.rustygnome.pickelhaube.tr064.Tr064Exception
import org.rustygnome.pickelhaube.tr064.UserRights
import org.rustygnome.pickelhaube.platform.NetworkFailure
import org.rustygnome.pickelhaube.platform.networkFailureOf

/**
 * An error shown to the user.
 * [settingsRelated] is true when fixing it most likely means changing the router settings
 * (host, port, HTTPS, user, password) – the UI then offers a shortcut to the settings.
 */
data class BoxError(
    val title: UiText,
    val detail: UiText,
    val settingsRelated: Boolean,
    /** The request to the box that failed, and its answer – shown on request; null when not known. */
    val technical: TechnicalDetails? = null,
    /**
     * Likely to pass by itself – the box not answering, not found, busy (right after a network change,
     * say): in the dialer and the picker only a quiet note with "try again", not a dialog in the way.
     */
    val passing: Boolean = false,
)

/** The failed request to the box ([call]) and what came back ([answer]), for the error's technical details. */
data class TechnicalDetails(val call: Tr064Call, val answer: String)

/**
 * The technical details of a failed request to the box as plain text, the same in
 * every language – to be read, or copied into a message. Long arguments (a phone book entry) are
 * shortened.
 */
fun TechnicalDetails.asText(): String = buildString {
    // "urn:dslforum-org:service:X_AVM-DE_OnTel:1" → "X_AVM-DE_OnTel:1"
    appendLine("${call.service.substringAfter("service:")} · ${call.action}")
    call.arguments.forEach { (name, value) ->
        val shown = if (value.length > MAX_ARGUMENT) value.take(MAX_ARGUMENT) + "… (${value.length})" else value
        appendLine("  $name = $shown")
    }
    appendLine(answer)
    append(call.target)
}

private const val MAX_ARGUMENT = 120

/**
 * Turns technical exceptions into messages that say what is wrong and what to check. [rights]: what
 * the box says the user may do, if known – to name the missing right when the box refuses.
 */
fun describeError(e: Throwable, config: FritzConfig, rights: UserRights? = null): BoxError =
    describeCause(e, config, rights).copy(
        technical = e.suppressedExceptions.filterIsInstance<Tr064Call>().firstOrNull()?.let { TechnicalDetails(it, answerOf(e, it)) },
    )

/** What came back for a failed [call]: the HTTP status, and the box' error code or what went wrong. */
private fun answerOf(e: Throwable, call: Tr064Call): String = listOfNotNull(
    call.status?.let { "HTTP $it" },
    when (e) {
        is Tr064Exception -> "UPnP ${e.errorCode ?: "?"} ${e.errorDescription.orEmpty()}".trim()
        is AuthenticationException, is HttpStatusException -> null
        else -> "${e.typeName}: ${e.message.orEmpty()}"
    },
).joinToString(" · ").ifEmpty { e.typeName }

/** The simple name of the exception's class, as in a stack trace. */
private val Throwable.typeName: String get() = this::class.simpleName ?: "Exception"

private fun describeCause(e: Throwable, config: FritzConfig, rights: UserRights?): BoxError {
    val target = "${config.host}:${config.port}"
    return when (e) {
        is AuthenticationException -> BoxError(
            uiText(Res.string.error_login_title),
            uiText(
                Res.string.error_login,
                config.username.ifEmpty { null } ?: uiText(Res.string.error_empty_user),
            ),
            settingsRelated = true,
        )
        is OtherBoxException -> BoxError(
            uiText(Res.string.error_other_box_title),
            uiText(Res.string.error_other_box, e.host, e.boxName),
            settingsRelated = true,
        )
        is SecondFactorNotConfirmedException -> BoxError(
            uiText(Res.string.error_not_confirmed_title),
            uiText(Res.string.error_not_confirmed),
            settingsRelated = false,
        )
        is Tr064Exception -> when (e.errorCode) {
            Tr064Exception.SECOND_FACTOR_BLOCKED -> BoxError(
                uiText(Res.string.error_confirmation_blocked_title),
                uiText(Res.string.error_confirmation_blocked),
                settingsRelated = false,
            )
            Tr064Exception.SECOND_FACTOR_BUSY -> BoxError(
                uiText(Res.string.error_confirmation_busy_title),
                uiText(Res.string.error_confirmation_busy),
                settingsRelated = false,
            )
            Tr064Exception.NOT_AUTHORIZED -> BoxError(
                uiText(Res.string.error_not_authorized_title),
                if (rights?.phone == false) {
                    uiText(Res.string.error_not_authorized_right, config.username, uiText(Res.string.right_phone))
                } else {
                    uiText(Res.string.error_not_authorized, config.username)
                },
                settingsRelated = true,
            )
            401 -> BoxError(
                uiText(Res.string.error_no_dial_help_title),
                uiText(Res.string.error_no_dial_help),
                settingsRelated = false,
            )
            else -> BoxError(
                e.errorCode?.let { uiText(Res.string.error_router_code_title, it.toString()) }
                    ?: uiText(Res.string.error_router_title),
                // The box' own description (English, from the TR-064 fault).
                UiText.Raw(e.errorDescription ?: e.message.orEmpty()),
                settingsRelated = false,
            )
        }
        is HttpStatusException -> if (e.code == 503) BoxError(
            uiText(Res.string.error_router_busy_title),
            uiText(Res.string.error_router_busy),
            settingsRelated = false,
            passing = true,
        ) else BoxError(
            uiText(Res.string.error_unexpected_title),
            uiText(Res.string.error_unexpected, target, e.code),
            settingsRelated = true,
        )
        else -> describeNetworkFailure(e, config, target)
    }
}

/** A connection that failed – the box not found, not reached, not answering, TLS – or anything else. */
private fun describeNetworkFailure(e: Throwable, config: FritzConfig, target: String): BoxError =
    when (networkFailureOf(e)) {
        NetworkFailure.UNKNOWN_HOST -> BoxError(
            uiText(Res.string.error_not_found_title),
            uiText(Res.string.error_not_found, config.host),
            settingsRelated = true,
            passing = true,
        )
        NetworkFailure.UNREACHABLE -> BoxError(
            uiText(Res.string.error_cannot_connect_title),
            uiText(Res.string.error_cannot_connect, target, FritzConfig.HTTP_PORT, FritzConfig.HTTPS_PORT),
            settingsRelated = true,
            passing = true,
        )
        NetworkFailure.TIMEOUT -> BoxError(
            uiText(Res.string.error_no_answer_title),
            uiText(Res.string.error_no_answer, target),
            settingsRelated = true,
            passing = true,
        )
        NetworkFailure.TLS -> BoxError(
            uiText(Res.string.error_ssl_title),
            if (config.useHttps) uiText(Res.string.error_ssl_https, target, FritzConfig.HTTPS_PORT, e.message.orEmpty())
            else UiText.Raw(e.message.orEmpty()),
            settingsRelated = true,
        )
        null -> {
            val message = e.message ?: e.typeName
            BoxError(
                uiText(Res.string.error_connection_title),
                if (!config.useHttps && config.port == FritzConfig.HTTPS_PORT) {
                    uiText(Res.string.error_connection_https_port, message, FritzConfig.HTTPS_PORT)
                } else {
                    UiText.Raw(message)
                },
                settingsRelated = true,
            )
        }
    }
