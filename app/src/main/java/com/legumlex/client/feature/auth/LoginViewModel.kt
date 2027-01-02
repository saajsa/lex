package com.legumlex.client.feature.auth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.AuthRepository
import com.legumlex.client.data.auth.Door
import com.legumlex.client.data.auth.signInAgain
import com.legumlex.client.data.auth.LoginResult
import com.legumlex.client.data.auth.SessionEvents
import com.legumlex.client.data.auth.SignInException
import com.legumlex.client.data.auth.TokenStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LoginState {
    data object Idle    : LoginState
    data object Loading : LoginState
    data class Success(val result: LoginResult) : LoginState
    data class Error(val message: String) : LoginState
}

/**
 * Sign-in by mobile, in two steps: the number, then the code. `ref` names
 * the code sent; `canSms` offers "Send by SMS instead" (the server allows it
 * 30 seconds after the WhatsApp); `resendIn` counts down to a new code.
 */
data class MobileState(
    val number: String = "",
    val ref: String? = null,
    val sentNote: String = "",
    val canSms: Boolean = false,
    val resendIn: Int = 0,
    val info: String? = null,
)

class LoginViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val repo = AuthRepository(
        api    = ApiClient.get(app),
        tokens = TokenStore(app),
        cacheDir = app.cacheDir,
    )

    // A session the server ended opens the screen with its note.
    private val _state = MutableStateFlow<LoginState>(
        SessionEvents.notice.value?.let { LoginState.Error(it) } ?: LoginState.Idle
    )
    val state: StateFlow<LoginState> = _state.asStateFlow()

    // The number and the code sent survive the process being killed behind Credential Manager or the messages app.
    private val _mobile = MutableStateFlow(
        MobileState(number = saved["number"] ?: "", ref = saved["ref"], sentNote = saved["note"] ?: ""),
    )
    val mobile: StateFlow<MobileState> = _mobile.asStateFlow()

    private var watch: Job? = null

    /** REQ-177 D1: both a client and a junior or clerk; held in memory only (the ticket lasts 10 minutes). */
    var choice by mutableStateOf<Door.Choose?>(null)
        private set
    /** REQ-183: the side of the window, sent with every sign-in. */
    var door = "client"

    /** The mobile asked for has no account to sign in to (the server's `unverified`). */
    var unknownNumber by mutableStateOf(false)
        private set

    /** REQ-184: the office tapped at the choice; the sign-in lands there. */
    var office: Int? = null
        private set
    /** Whether the sign-in was proved by an email address (Google or a password), not by the mobile. */
    var byEmail = false
        private set
    fun choose(key: String) {
        val to = key.substringBefore(':')
        office = key.substringAfter(':', "").toIntOrNull()
        val ticket = choice?.ticket ?: return
        if (_state.value is LoginState.Loading) return
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.choose(ticket, to, door).onFailure {
                val say = signInAgain(it) ?: return@onFailure
                // The code behind this ticket is used: not back to its boxes.
                choice = null; changeNumber(); forgetTyped(); startAgain = true
                _state.value = LoginState.Error(say)
                return@launch
            }.handleResult()
        }
    }

    /** The window goes to the page with the ways to sign in, keeping the sentence. */
    var startAgain by mutableStateOf(false)

    fun dropChoice() { choice = null; clearError() }

    /** The success has been acted on. */
    fun used() { _state.value = LoginState.Idle }

    /** A Google sign-in that made a lead on the Counsel side, given up. */
    fun forgetSignIn() { viewModelScope.launch { repo.forget() } }

    // Typed secrets: held in memory only (they survive rotation), never written to saved state.
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var code by mutableStateOf("")

    /** Leaving a step forgets the password and the code. */
    fun forgetTyped() { password = ""; code = "" }

    init {
        SessionEvents.notice.value = null
        _mobile.value.ref?.let(::startWatch)
        viewModelScope.launch {
            _mobile.collect { saved["number"] = it.number; saved["ref"] = it.ref; saved["note"] = it.sentNote }
        }
    }

    fun onNumberChange(number: String) {
        _mobile.update { it.copy(number = number.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20)) }
    }

    /** Step 1: send the code. A number not verified for sign-in gets the server's alert. */
    fun onSendCode() {
        val number = _mobile.value.number
        if (number.count { it.isDigit() } < 10) {
            _state.value = LoginState.Error("Enter your 10-digit mobile number.")
            return
        }
        stopWatch()
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.requestCode(number)
                .onSuccess { sent ->
                    _state.value = LoginState.Idle
                    _mobile.update {
                        it.copy(ref = sent.ref, canSms = false, info = null, resendIn = sent.resendAfter,
                            sentNote = listOf(sent.message, "Enter the 6-digit code sent to ${sent.to}.")
                                .filter { s -> s.isNotBlank() }.joinToString(" "))
                    }
                    startWatch(sent.ref)
                }
                .onFailure { e ->
                    unknownNumber = (e as? SignInException)?.error == "unverified"
                    _state.value = LoginState.Error(e.message ?: "The code could not be sent.")
                }
        }
    }

    /** Step 2: the code. Six digits sign in; a dead code goes back to step 1. */
    fun onCode(code: String) {
        byEmail = false
        val ref = _mobile.value.ref ?: return
        if (code.length != 6) {
            _state.value = LoginState.Error("Enter all 6 digits of the code.")
            return
        }
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.signInWithCode(ref, code, door)
                .onSuccess { stopWatch() }
                .onFailure { e ->
                    if ((e as? SignInException)?.error in setOf<String?>("locked", "expired", "used")) changeNumber()
                }
                .handleResult()
        }
    }

    fun onSendBySms() {
        val ref = _mobile.value.ref ?: return
        viewModelScope.launch {
            _mobile.update { it.copy(canSms = false) }
            repo.codeBySms(ref)
                .onSuccess { note ->
                    clearError()
                    _mobile.update { it.copy(info = note) }
                }
                .onFailure { e ->
                    _mobile.update { it.copy(canSms = true) }
                    _state.value = LoginState.Error(e.message ?: "The SMS could not be sent.")
                }
        }
    }

    /** Back to step 1, keeping the number typed. */
    fun changeNumber() {
        stopWatch()
        code = ""
        _mobile.update { MobileState(number = it.number) }
    }

    // Counts down to "Send a new code", and asks the server every 5 seconds
    // whether the SMS may be offered, until it may or the code is spent.
    private fun startWatch(ref: String) {
        watch = viewModelScope.launch {
            var polling = true
            var tick = 0
            while (true) {
                delay(1_000)
                tick++
                _mobile.update { it.copy(resendIn = (it.resendIn - 1).coerceAtLeast(0)) }
                if (polling && tick % 5 == 0) {
                    repo.codeStatus(ref).onSuccess { st ->
                        if (st.state != "sent") polling = false
                        if (st.canSms && _mobile.value.info == null) {
                            _mobile.update { it.copy(canSms = true) }
                            polling = false
                        }
                    }
                }
                if (!polling && _mobile.value.resendIn == 0) break
            }
        }
    }

    private fun stopWatch() {
        watch?.cancel()
        watch = null
    }

    /** Called by EntryScreen once Credential Manager returns a Google ID token. */
    fun onIdTokenReceived(idToken: String) {
        byEmail = true
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.signInWithGoogle(idToken, door).handleResult()
        }
    }

    /** DEBUG BUILDS ONLY (REQ-116 A2): a new test lead from the dev host, as after a Google lead sign-in. */
    fun onDevLead(email: String, name: String) {
        if (!com.legumlex.client.BuildConfig.DEBUG) return
        if (email.isBlank()) { _state.value = LoginState.Error("Enter an email address."); return }
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.signInDevLead(email, name).handleResult()
        }
    }

    /** DEBUG BUILDS ONLY: a sample associate from the dev host. */
    fun onDevAssociate(person: Int) {
        if (!com.legumlex.client.BuildConfig.DEBUG) return
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.signInDevAssociate(person).handleResult()
        }
    }

    /** A sign-up's Google that turned out to be a junior's or clerk's sign-in, or both. */
    fun arrived(result: LoginResult) { byEmail = true; Result.success(result).handleResult() }

    /** Called by EntryScreen when the user submits the email/password form. */
    fun onEmailLogin(email: String, password: String) {
        byEmail = true
        if (email.isBlank() || password.isBlank()) {
            _state.value = LoginState.Error("Enter your email and password.")
            return
        }
        viewModelScope.launch {
            _state.value = LoginState.Loading
            repo.signInWithEmail(email, password, door).handleResult()
        }
    }

    private fun Result<LoginResult>.handleResult() {
        onSuccess {
            val door = it.door
            if (door is Door.Choose) { choice = door; _state.value = LoginState.Idle }
            else { choice = null; _state.value = LoginState.Success(it) }
        }
        onFailure { e ->
            val raw = (e as? SignInException)?.message ?: e.message
            // The core's wording speaks of a "username"; clients sign in by email.
            val msg = when {
                raw == null -> "Sign-in could not be completed. Please try again."
                raw.contains("username or password", ignoreCase = true) -> "The email address or password is incorrect."
                else -> raw
            }
            _state.value = LoginState.Error(msg)
        }
    }

    /** Called by EntryScreen if user cancelled the Google sheet. */
    fun onCancelled() {
        if (_state.value is LoginState.Loading) _state.value = LoginState.Idle
    }

    /** Called by EntryScreen for credential-manager errors before the API call. */
    fun onCredentialError(message: String) {
        _state.value = LoginState.Error(message)
    }

    fun clearError() {
        unknownNumber = false
        if (_state.value is LoginState.Error) _state.value = LoginState.Idle
    }
}
