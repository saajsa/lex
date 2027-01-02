package com.legumlex.client.data.api

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.http.Field
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Multipart
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

// Endpoint stubs for the customers_api module. Response payloads are intentionally
// loose at this stage (Map<String, Any?>) — model classes get added screen-by-screen
// as we implement each feature against the real response shape.
interface ApiService {

    // --- Authentication ---

    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication")
    suspend fun login(
        @Field("email") email: String,
        @Field("password") password: String,
        // REQ-183: the side of the sign-in page used, client | counsel; the answer's `open` follows it.
        @Field("door") door: String? = null,
    ): Map<String, Any?>

    @GET("authentication/me")
    suspend fun me(): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication/google")
    suspend fun loginWithGoogle(
        @Field("id_token") idToken: String,
        /** REQ-184: "1" from the counsel's sign up only: a junior or clerk then opens a workspace of their own with the same address. */
        @Field("own") own: String? = null,
        // Someone with no client account signs in as a lead (owner, 2026-10-20).
        @Field("allow_lead") allowLead: String = "1",
        // REQ-177 D1: one door for juniors and clerks too; the answer's `role` says which.
        @Field("allow_associate") allowAssociate: String = "1",
        @Field("door") door: String? = null,
    ): Map<String, Any?>

    /** REQ-177 D1: both a client and an associate: [to] client | workspace. The ticket works once, for 10 minutes. */
    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication/choose")
    suspend fun choose(@Field("ticket") ticket: String, @Field("to") to: String, @Field("door") door: String? = null): Map<String, Any?>

    /** REQ-116 A2, DEBUG BUILDS ONLY (called only behind BuildConfig.DEBUG): a dev host's stand-in for the Google lead sign-in; 404 anywhere else. */
    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("dev/lead_session")
    suspend fun devLeadSession(@Field("email") email: String, @Field("name") name: String): Map<String, Any?>

    /** DEBUG BUILDS ONLY: a dev host's sample associate, answering as the code sign-in does; 404 anywhere else. */
    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("dev_associate")
    suspend fun devAssociateSession(@Field("person") person: Int): Map<String, Any?>

    @Headers("X-Skip-Auth: 1")
    @GET("authentication/google_config")
    suspend fun googleConfig(): Map<String, Any?>

    @GET("logout")
    suspend fun logout(): Map<String, Any?>

    // Sign-in by a code on WhatsApp (or SMS) to the contact's verified mobile:
    // request → { ref, to, message, resend_after }, or 403 error=unverified;
    // status → { state, can_sms, resend_in }; verify → the same body as login.
    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication/otp/request")
    suspend fun otpRequest(@Field("number") number: String): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication/otp/status")
    suspend fun otpStatus(@Field("ref") ref: String): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication/otp/sms")
    suspend fun otpSms(@Field("ref") ref: String): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST("authentication/otp/verify")
    suspend fun otpVerify(
        @Field("ref") ref: String,
        @Field("code") code: String,
        @Field("allow_associate") allowAssociate: String = "1",
        @Field("door") door: String? = null,
    ): Map<String, Any?>

    // --- Workspaces, profile, registry (as Mylex shows them) ---

    /** {tracks{litigation,projects,registry}, offered[], figures{total,awaiting,resolved,reports}} */
    @GET("dashboard/workspaces")
    suspend fun workspaces(): Map<String, Any?>

    /** REQ-103: Subscribe on a workspace wall: one free enquiry through the funnel; {data:{state:"requested"}}. */
    @FormUrlEncoded
    @POST("dashboard/subscribe")
    suspend fun subscribeWorkspace(@Field("workspace") workspace: String): Map<String, Any?>

    @GET("profile")
    suspend fun profile(): Map<String, Any?>

    /** REQ-177: one's own photo (404 without one), and a new one. */
    @GET("profile/photo")
    suspend fun ownPhoto(): ResponseBody

    @Multipart
    @POST("profile/photo")
    suspend fun ownPhotoSet(@Part file: MultipartBody.Part): Map<String, Any?>

    @FormUrlEncoded
    @POST("profile/state")
    suspend fun profileState(@Field("state") state: String): Map<String, Any?>

    /** REQ-123.6: the contact's own account-deletion request. */
    @GET("account/deletion")
    suspend fun accountDeletion(): Map<String, Any?>

    @FormUrlEncoded
    @POST("account/deletion")
    suspend fun requestAccountDeletion(@Field("confirm") confirm: String, @Field("reason") reason: String? = null): Map<String, Any?>

    @POST("account/deletion/cancel")
    suspend fun cancelAccountDeletion(): Map<String, Any?>

    /** Verify one's own mobile: step = request|status|sms|verify|updates|remove. */
    @FormUrlEncoded
    @POST("profile/phone/{step}")
    suspend fun profilePhone(
        @Path("step") step: String,
        @Field("number") number: String? = null,
        @Field("ref") ref: String? = null,
        @Field("code") code: String? = null,
        @Field("on") on: String? = null,
    ): Map<String, Any?>

    /** One person's client accounts: {accounts: [{id, client, label, kind, current}], proved}. */
    @GET("accounts")
    suspend fun accounts(): Map<String, Any?>

    /** Move to another of the person's accounts: {token, contact, client}, or {code, to, ref} when a code is needed. */
    @FormUrlEncoded
    @POST("accounts/switch")
    suspend fun accountSwitch(@Field("to") to: Int, @Field("side") side: String? = null): Map<String, Any?>

    /** The switch code: step = status|sms|verify. */
    @FormUrlEncoded
    @POST("accounts/switch/{step}")
    suspend fun accountSwitchStep(
        @Path("step") step: String,
        @Field("ref") ref: String,
        @Field("to") to: Int? = null,
        @Field("code") code: String? = null,
        /** REQ-184: the side the app stands on; an account without it is refused. */
        @Field("side") side: String? = null,
    ): Map<String, Any?>

    @GET("registry")
    suspend fun registry(): Map<String, Any?>

    @GET("registry/{id}")
    suspend fun registryAgreement(@Path("id") id: String): Map<String, Any?>

    // --- Dashboard ---

    @GET("dashboard/stats")
    suspend fun dashboardStats(): Map<String, Any?>

    @GET("dashboard/profile")
    suspend fun dashboardProfile(): Map<String, Any?>

    @GET("dashboard/next_hearing")
    suspend fun nextHearing(): Map<String, Any?>

    @GET("dashboard/recent_activity")
    suspend fun recentActivity(@Query("limit") limit: Int = 10): Map<String, Any?>

    @GET("dashboard/active_services")
    suspend fun activeServices(): Map<String, Any?>

    @GET("dashboard/legal_health")
    suspend fun legalHealth(): Map<String, Any?>

    @GET("dashboard/action_items")
    suspend fun dashboardActionItems(): Map<String, Any?>

    // Persist a swipe-to-dismiss. `key` is the action item's stable server id
    // (ActionItem.id, e.g. "invoice_42"); the dismissal sticks across refreshes.
    @FormUrlEncoded
    @POST("dashboard/action_dismiss")
    suspend fun dismissActionItem(
        @Field("key") key: String,
    ): Map<String, Any?>

    // Undo a swipe-to-dismiss: the item returns to action_items.
    @FormUrlEncoded
    @POST("dashboard/action_restore")
    suspend fun restoreActionItem(
        @Field("key") key: String,
    ): Map<String, Any?>

    @GET("dashboard/next_event")
    suspend fun dashboardNextEvent(): Map<String, Any?>

    @GET("dashboard/active_matters")
    suspend fun dashboardActiveMatters(): Map<String, Any?>

    @GET("dashboard/chamber")
    suspend fun dashboardChamber(): Map<String, Any?>

    @GET("notifications/unread_count")
    suspend fun notificationsUnreadCount(): Map<String, Any?>

    // --- Cases ---

    @GET("cases")
    suspend fun cases(
        @Query("id") id: String? = null,
        @Query("status") status: String? = null,
    ): Map<String, Any?>

    @GET("cases/timeline/{id}")
    suspend fun caseTimeline(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    // The PDF of a court order (the order copy on file) (streamed; caller closes the body).
    @Streaming
    @GET("cases/order-document/{orderId}")
    suspend fun downloadCaseOrderDocument(@retrofit2.http.Path("orderId") orderId: String): ResponseBody

    // A client-visible case file (Docs tab).
    @Streaming
    @GET("cases/document/{fileId}")
    suspend fun downloadCaseDocument(@retrofit2.http.Path("fileId") fileId: String): ResponseBody

    // --- Hearings ---

    @GET("hearings")
    suspend fun hearings(@Query("id") id: String? = null): Map<String, Any?>

    @GET("hearings/upcoming")
    suspend fun upcomingHearings(): Map<String, Any?>

    // --- Notifications ---

    @GET("notifications")
    suspend fun notifications(): Map<String, Any?>

    @PUT("notifications/{id}/read")
    suspend fun markNotificationRead(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    @PUT("notifications/mark_all_read")
    suspend fun markAllNotificationsRead(): Map<String, Any?>

    // --- Legal notices (two-way funnel) ---

    @GET("notices")
    suspend fun notices(): Map<String, Any?>

    /** One case's notices: raised from it, or the notice it grew out of. */
    @GET("notices")
    suspend fun caseNotices(@retrofit2.http.Query("case_id") caseId: String): Map<String, Any?>


    @GET("notices/{id}")
    suspend fun notice(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    // A client does not create notices (owner, 2026-10-20): no extract or create calls.

    @PUT("notices/{id}/approve")
    suspend fun approveNotice(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    /** Inline-stream a client-visible notice document (caller closes the body). */
    @Streaming
    @GET("notices/{id}/document/{fileId}")
    suspend fun downloadNoticeDocument(
        @retrofit2.http.Path("id") id: String,
        @retrofit2.http.Path("fileId") fileId: String,
    ): ResponseBody

    @GET("consultations")
    suspend fun consultations(
        @Query("id") id: String? = null,
        @Query("phase") phase: String? = null,
        @Query("status") status: String? = null,
        @Query("request_status") requestStatus: String? = null,
        @Query("type") type: String? = null,
        @Query("urgent") urgent: Int? = null,
        @Query("q") query: String? = null,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("ahc_state") ahcState: String? = null,
        @Query("order_pending_first") orderPendingFirst: Int? = null,
    ): Map<String, Any?>

    /** Cancel a pending self-initiated consultation request. */
    @retrofit2.http.DELETE("consultations/{id}")
    suspend fun deleteConsultation(@Path("id") consultationId: String): Map<String, Any?>

    /**
     * Terminal cancel at any non-terminal state — the design's "Close" sheet
     * action. Unlike DELETE (which only works while a request is still
     * pending), this writes `closure_reason='cancelled_by_client'` + the
     * proper lifecycle columns and works at any stage the consultation is
     * still open. Idempotent — re-calling on an already-closed row returns
     * 200 with the existing closed_at / closure_reason.
     */
    @FormUrlEncoded
    @POST("consultations/{id}/cancel")
    suspend fun cancelConsultation(
        @Path("id") consultationId: String,
        @Field("reason") reason: String? = null,
    ): Map<String, Any?>

    /**
     * Parent / linked child consultation chain for an AHC ↔ General pair.
     * One round-trip serves both directions so the detail screen renders
     * the "Spawned from" / "Spawns" link card without a follow-up call.
     * Both `parent` and `linked` may be null.
     */
    @GET("consultations/{id}/linkage")
    suspend fun consultationLinkage(@Path("id") consultationId: String): Map<String, Any?>

    /**
     * Update the client's preferred date/time before staff has confirmed a real
     * slot. Form-encoded since the server reads both `php://input` parsed
     * params and POST in fallback.
     */
    @FormUrlEncoded
    @retrofit2.http.PUT("consultations/{id}/preferred")
    suspend fun updateConsultationPreferred(
        @Path("id") consultationId: String,
        @Field("preferred_date") preferredDate: String?,
        @Field("preferred_time") preferredTime: String?,
    ): Map<String, Any?>

    /** Remove a file the client uploaded themselves. */
    @retrofit2.http.DELETE("consultations/attachments/{fid}")
    suspend fun deleteConsultationAttachment(@Path("fid") fileId: String): Map<String, Any?>

    /** Client-initiated waive of a doc-request — "Not Available To Me". */
    @FormUrlEncoded
    @POST("consultations/doc_requests/{rid}/decline")
    suspend fun declineDocRequest(
        @Path("rid") requestId: String,
        @Field("reason") reason: String,
    ): Map<String, Any?>

    /** Stream the AHC source PDF for the given consultation. */
    @Streaming
    @GET("consultations/{id}/ahc/document")
    suspend fun downloadAhcDocument(@Path("id") consultationId: String): ResponseBody

    @GET("consultations/ahc/{id}")
    suspend fun consultationAhc(@Path("id") consultationId: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("consultations/create")
    suspend fun createConsultation(
        @Field("type")           type: String,
        @Field("tag")            tag: String,
        @Field("note")           note: String,
        @Field("is_urgent")      isUrgent: Int,
        @Field("priority")       priority: String,
        @Field("preferred_date") preferredDate: String,
        @Field("preferred_time") preferredTime: String,
        @Field("case_link_id")   caseLinkId: String,
    ): Map<String, Any?>

    @GET("consultations/doc_requests/{id}")
    suspend fun consultationDocRequests(@Path("id") consultationId: String): Map<String, Any?>

    /**
     * Client uploads a file against a pending doc-request row. The server
     * stores it in tblfiles (rel_type='consultation', tag='doc_req_<rid>'),
     * flips the request to status='uploaded', and binds the file id.
     */
    @Multipart
    @POST("consultations/doc_requests/{rid}/fulfill")
    suspend fun fulfillDocRequest(
        @Path("rid") requestId: String,
        @Part file: MultipartBody.Part,
    ): Map<String, Any?>

    /** Stream back the file the client uploaded to fulfil a doc-request row. */
    @Streaming
    @GET("consultations/doc_requests/{rid}/file")
    suspend fun downloadDocRequestFile(@Path("rid") requestId: String): ResponseBody

    /**
     * List the files visible to the client on a consultation — staff-shared
     * docs (visible_to_customer=1) plus the client's own uploads.
     */
    @GET("consultations/{id}/attachments")
    suspend fun consultationAttachments(@Path("id") consultationId: String): Map<String, Any?>

    /** Upload a client-authored attachment to the consultation. */
    @Multipart
    @POST("consultations/{id}/attachments")
    suspend fun uploadConsultationAttachment(
        @Path("id") consultationId: String,
        @Part file: MultipartBody.Part,
    ): Map<String, Any?>

    @GET("consultations/appointment/{id}")
    suspend fun consultationAppointment(@Path("id") consultationId: String): Map<String, Any?>

    // --- Digital Office (booking — DO is the front door, consultation is the record)

    /**
     * Start a DO session for the given advocate. Returns session_id + a `free`
     * flag. A paid session's fee is an invoice once the advocate accepts
     * (doFeeInvoice), paid on the website.
     */
    @FormUrlEncoded
    @POST("digital_office/sessions")
    suspend fun startDoSession(
        @Field("advocate_staff_id") advocateStaffId: String,
    ): Map<String, Any?>

    /**
     * Submit the intake brief. On success the server has generated a Meet
     * link, created the backing consultation, and flipped the session to
     * in_progress. Response carries consultation_id — the app navigates to
     * the consultation detail and treats it as the canonical record.
     */
    @FormUrlEncoded
    @POST("digital_office/sessions/{id}/intake")
    suspend fun submitDoIntake(
        @Path("id") sessionId: String,
        @Field("intake_text") intakeText: String,
    ): Map<String, Any?>

    /** The accepted session's fee as an invoice: {invoice_id, pay_url} — paid on the website. */
    @POST("digital_office/sessions/{id}/invoice")
    suspend fun doFeeInvoice(@Path("id") sessionId: String): Map<String, Any?>

    /** Current state of a DO session — useful for resuming after a backgrounded intake. */
    @GET("digital_office/sessions/{id}")
    suspend fun getDoSession(@Path("id") sessionId: String): Map<String, Any?>

    /**
     * Cancel a DO session at any pre-confirmed state (server migration 106).
     * Frees the advocate slot immediately so the next walk-in/waitroom can
     * proceed. Idempotent; returns 200 on already-cancelled rows.
     */
    @POST("digital_office/sessions/{id}/cancel")
    suspend fun cancelDoSession(@Path("id") sessionId: String): Map<String, Any?>

    /**
     * Caller's active waitroom rows across all advocates queued for. Drives
     * the home-screen "you're in queue" banner + the queue management sheet.
     */
    @GET("digital_office/waitroom")
    suspend fun getDoWaitroom(): Map<String, Any?>

    /**
     * Join an advocate's cabin queue. Server enforces that the advocate must
     * be online AND either busy or already queued; if the cabin is free the
     * caller is told to book a session directly (code=cabin_free).
     */
    @FormUrlEncoded
    @POST("digital_office/waitroom/join")
    suspend fun joinDoWaitroom(
        @Field("advocate_staff_id") advocateStaffId: String,
    ): Map<String, Any?>

    /** Leave a waitroom row owned by the caller. */
    @FormUrlEncoded
    @POST("digital_office/waitroom/leave")
    suspend fun leaveDoWaitroom(
        @Field("waitroom_id") waitroomId: String,
    ): Map<String, Any?>

    /**
     * For a DIGITAL_OFFICE consultation, returns the backing
     * digital_office_sessions row (Meet link, current status, advocate).
     * Replaces consultationAppointment for the DO detail screen.
     */
    @GET("consultations/do_session/{id}")
    suspend fun consultationDoSession(@Path("id") consultationId: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("consultations/reply/{id}")
    suspend fun sendConsultationReply(
        @Path("id") consultationId: String,
        @Field("message") message: String,
    ): Map<String, Any?>

    // --- AHC submission funnel ---

    @GET("ahc/current")
    suspend fun ahcCurrent(): Map<String, Any?>

    @POST("ahc/start")
    suspend fun ahcStart(): Map<String, Any?>

    @FormUrlEncoded
    @PUT("ahc/confirm")
    suspend fun ahcConfirm(
        @Field("contract_type") contractType: String,
        @Field("parties") parties: String,
        @Field("concern") concern: String,
    ): Map<String, Any?>

    @Multipart
    @POST("ahc/upload")
    suspend fun ahcUpload(@Part file: MultipartBody.Part): Map<String, Any?>

    @DELETE("ahc/upload")
    suspend fun ahcDeleteUpload(@Query("file_id") fileId: String): Map<String, Any?>

    @POST("ahc/advance")
    suspend fun ahcAdvance(): Map<String, Any?>

    @POST("ahc/pay/init")
    suspend fun ahcPayInit(): Map<String, Any?>

    @GET("ahc/status")
    suspend fun ahcStatus(): Map<String, Any?>

    @POST("ahc/abandon")
    suspend fun ahcAbandon(): Map<String, Any?>

    // --- Invoices ---

    @GET("invoices")
    suspend fun invoices(@Query("id") id: String? = null): Map<String, Any?>

    /** What paying this invoice offers: {due, due_formatted, can_change_amount, minimum, gateways:[{id,label}], refusal}. */
    @GET("invoices/{id}/pay")
    suspend fun invoicePayOptions(@Path("id") id: Int): Map<String, Any?>

    /**
     * Start a payment of [amount] (rupees) through [gateway]: Razorpay's order
     * {gateway: razorpay, order_id, key_id, amount_paise, …}, PayU's signed
     * form {gateway: payu, action, fields, txnid}, or {choose, labels}.
     */
    @FormUrlEncoded
    @POST("invoices/{id}/pay")
    suspend fun invoicePay(@Path("id") id: Int, @Field("amount") amount: String, @Field("gateway") gateway: String?): Map<String, Any?>

    /** A Razorpay payment the sheet returned, verified and recorded by the server. */
    @FormUrlEncoded
    @POST("invoices/{id}/pay/verify")
    suspend fun invoicePayVerify(
        @Path("id") id: Int,
        @Field("razorpay_order_id") orderId: String,
        @Field("razorpay_payment_id") paymentId: String,
        @Field("razorpay_signature") signature: String,
    ): Map<String, Any?>

    /** Pay first (REQ-113): the order behind a pay_token; same shapes as invoices/{id}/pay, with no invoice until paid. */
    @FormUrlEncoded
    @POST("payfirst/{token}/pay")
    suspend fun payfirstPay(@Path("token") token: String, @Field("gateway") gateway: String?): Map<String, Any?>

    /** A Razorpay payment the sheet returned: {invoice_id} once recorded. */
    @FormUrlEncoded
    @POST("payfirst/{token}/verify")
    suspend fun payfirstVerify(
        @Path("token") token: String,
        @Field("razorpay_order_id") orderId: String,
        @Field("razorpay_payment_id") paymentId: String,
        @Field("razorpay_signature") signature: String,
    ): Map<String, Any?>

    /** A PayU checkout after its page closed: {state: open|pending|captured|failed|flagged, invoice_id}. */
    @GET("payfirst/{token}/status")
    suspend fun payfirstStatus(@Path("token") token: String, @Query("txnid") txnid: String): Map<String, Any?>

    /** A PayU checkout after its page closed: {state: open|pending|captured|failed|flagged, message, due}. */
    @GET("invoices/{id}/pay/status")
    suspend fun invoicePayStatus(@Path("id") id: Int, @Query("txnid") txnid: String): Map<String, Any?>

    // --- Documents ---

    @GET("documents")
    suspend fun documents(
        @Query("rel_type") relType: String? = null,
        @Query("q") query: String? = null,
        @Query("tag") tag: String? = null,
        @Query("case_id") caseId: String? = null,
        @Query("rel_id") relId: String? = null,
    ): Map<String, Any?>

    // @Streaming so Retrofit hands us the raw response body without buffering
    // the whole file into memory. Critical for large PDFs.
    @Streaming
    @GET("documents/download/{id}")
    suspend fun downloadDocument(@Path("id") id: String): ResponseBody

    // --- Projects & Tasks ---

    @GET("projects")
    suspend fun projects(@Query("status") status: String? = null): Map<String, Any?>

    @GET("projects/{id}")
    suspend fun project(@Path("id") id: String): Map<String, Any?>

    @GET("projects/{id}/tasks")
    suspend fun projectTasks(@Path("id") id: String): Map<String, Any?>

    @GET("projects/{id}/milestones")
    suspend fun projectMilestones(@Path("id") id: String): Map<String, Any?>

    @GET("projects/{id}/files")
    suspend fun projectFiles(@Path("id") id: String): Map<String, Any?>

    @GET("projects/{id}/activity")
    suspend fun projectActivity(@Path("id") id: String): Map<String, Any?>

    @GET("tasks/{id}")
    suspend fun task(@Path("id") id: String): Map<String, Any?>

    // --- Projects & Tasks: client write / interaction layer ---

    /** Client posts a comment on a project task (gated by comment_on_tasks). */
    @FormUrlEncoded
    @POST("tasks/{id}/comments")
    suspend fun postTaskComment(
        @Path("id") taskId: String,
        @Field("content") content: String,
    ): Map<String, Any?>

    /** Client creates a task (auto-assigned, client-visible; gated by create_tasks). */
    @FormUrlEncoded
    @POST("projects/{id}/tasks")
    suspend fun createProjectTask(
        @Path("id") projectId: String,
        @Field("name") name: String,
        @Field("startdate") startDate: String,
        @Field("duedate") dueDate: String? = null,
        @Field("priority") priority: Int = 2,
        @Field("milestone") milestone: Int = 0,
        @Field("description") description: String? = null,
    ): Map<String, Any?>

    /** Client uploads a file to a project (gated by upload_files). */
    @Multipart
    @POST("projects/{id}/files")
    suspend fun uploadProjectFile(
        @Path("id") projectId: String,
        @Part file: MultipartBody.Part,
    ): Map<String, Any?>

    /** Stream a customer-visible project file inline. */
    @Streaming
    @GET("projects/files/{fileId}")
    suspend fun downloadProjectFile(@Path("fileId") fileId: String): ResponseBody

    /** Client-visible discussion threads for a project (gated by open_discussions). */
    @GET("projects/{id}/discussions")
    suspend fun projectDiscussions(@Path("id") id: String): Map<String, Any?>

    /** One discussion thread with its comments. */
    @GET("projects/discussions/{id}")
    suspend fun projectDiscussion(@Path("id") discussionId: String): Map<String, Any?>

    /** Client starts a discussion on a project (gated by open_discussions). */
    @FormUrlEncoded
    @POST("projects/{id}/discussions")
    suspend fun startProjectDiscussion(
        @Path("id") projectId: String,
        @Field("subject") subject: String,
        @Field("description") description: String,
    ): Map<String, Any?>

    /** Client replies in a discussion thread. */
    @FormUrlEncoded
    @POST("projects/discussions/{id}/comments")
    suspend fun postDiscussionComment(
        @Path("id") discussionId: String,
        @Field("content") content: String,
    ): Map<String, Any?>

    // --- REQ-055: the demo's feedback and error reports ---

    /** Report A Problem (REQ-151): kind, text, app, version, screen, device, android, request_path, request_code, screenshot → {status, ticket, message}. */
    @Multipart
    @POST("reports")
    suspend fun sendReport(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    /** My Reports: {status, data:[{ticket, kind, text, date, status}]}; 404 on a server without REQ-151. */
    @GET("reports")
    suspend fun myReports(): Map<String, Any?>

    /** Send Feedback: message (1–4000), optional screenshot (jpeg/png ≤5 MB), screen, app_version, version_code, os, device → {status, message}. */
    @Multipart
    @POST("app/feedback")
    suspend fun appFeedback(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    /** The app's error reports, up to 10 ({reports:[…]}) → {status, accepted:[ids]}. Sent without the sign-in: a stale one must never sign the person out. */
    @Headers("X-Skip-Auth: 1")
    @POST("app/errors")
    suspend fun appErrors(@Body body: @JvmSuppressWildcards Map<String, Any?>): Map<String, Any?>

    // --- Mobile device (FCM) registration ---

    @FormUrlEncoded
    @POST("mobile_devices/register")
    suspend fun registerDevice(
        @Field("device_id") deviceId: String,
        @Field("platform") platform: String = "android",
        @Field("fcm_token") fcmToken: String,
        @Field("device_name") deviceName: String? = null,
        @Field("os_version") osVersion: String? = null,
        @Field("app_version") appVersion: String? = null,
    ): Map<String, Any?>

    // --- The Legum Lex desk (Consult), as a portal client meets it ---

    /** {data:{is_active, base_price, document_types[], max_file_size, max_files, max_total_size, min_chars, max_chars, entity_types[], phone_required, countries[{code,name,dial}], firm, context{...}}} */
    @GET("desk")
    suspend fun desk(): Map<String, Any?>

    /** The desk's reading of a question (cases_desk_read): {data:{verdict, follow_up, area, urgency, urgency_reason, place, intent, related, documents[], reading}} */
    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("desk/check")
    suspend fun deskCheck(@Field("text") text: String, @Field("matter_id") matterId: String? = null, @Field("conversation") conversation: String? = null, @Field("lang") lang: String? = null,
                          @Field("desk_v") deskV: Int? = null, @Field("insist") insist: Int? = null, @Field("consult_wish") consultWish: Int? = null,
                          @Field("route_ctx") routeCtx: String? = null, @Field("route_last") routeLast: String? = null): Map<String, Any?>

    /** Lex's next follow-up question: {data:{success, question ('' = none), topic, done}}. `asked` is how many have been asked so far (the reading's own counts as the first). */
    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("desk/gather")
    suspend fun deskGather(@Field("text") text: String, @Field("asked") asked: Int, @Field("lang") lang: String? = null, @Field("docs") docs: String? = null, @Field("conversation") conversation: String? = null,
                           @Field("mode") mode: String? = null, @Field("topics") topics: String? = null, @Field("cheque_dates") chequeDates: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("lead/desk/gather")
    suspend fun leadDeskGather(@Field("text") text: String, @Field("asked") asked: Int, @Field("lang") lang: String? = null, @Field("docs") docs: String? = null, @Field("conversation") conversation: String? = null,
                               @Field("mode") mode: String? = null, @Field("topics") topics: String? = null, @Field("cheque_dates") chequeDates: String? = null): Map<String, Any?>

    /** enquiry_text, entity_type, phone, country, country_other, desk_reading, session_hash, submission_key, deadline_flag, deadline_date, attachments[] */
    @Multipart
    @POST("desk/enquiry")
    suspend fun deskEnquiry(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    /** The fee for a written enquiry, as an invoice paid on its public page: {invoice_id, pay_url, total}; or {is_free | already_processed, step, consultation_id}. */
    @FormUrlEncoded
    @POST("desk/pay")
    suspend fun deskPay(@Field("session_hash") sessionHash: String): Map<String, Any?>

    /** An unpaid enquiry set aside (Funnel_orchestrator::discard_unpaid). */
    @FormUrlEncoded
    @POST("desk/discard")
    suspend fun deskDiscard(@Field("session_hash") sessionHash: String): Map<String, Any?>

    /** Lex's first turn after sign-in (REQ-029): {turns (JSON [{role: guest|desk, text}]), lang?, conversation?} -> {success, kind story|question|route, reply, nonmatter?, insist?, route…, lang}. */
    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("desk/resume")
    suspend fun deskResume(@Field("turns") turns: String, @Field("lang") lang: String? = null, @Field("conversation") conversation: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("lead/desk/resume")
    suspend fun leadDeskResume(@Field("turns") turns: String, @Field("lang") lang: String? = null, @Field("conversation") conversation: String? = null): Map<String, Any?>

    /** Lex's closing turn (REQ-023): {text, lang?, chose? consultation|written, person? 1} -> {success, say, source ai|fixed, fee_display, fee_paise}; 429 when rate-limited. */
    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("desk/close")
    suspend fun deskClose(@Field("text") text: String, @Field("lang") lang: String? = null, @Field("chose") chose: String? = null, @Field("person") person: Int? = null, @Field("note") note: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("lead/desk/close")
    suspend fun leadDeskClose(@Field("text") text: String, @Field("lang") lang: String? = null, @Field("chose") chose: String? = null, @Field("person") person: Int? = null, @Field("note") note: String? = null): Map<String, Any?>

    // The enquiry's verified mobile number (REQ-018): a WhatsApp code of this enquiry session. All answer {data:{session_hash, ...}}; refusals are 422 {code, message}.
    @FormUrlEncoded
    @POST("desk/phone_code")
    suspend fun deskPhoneCode(@Field("number") number: String, @Field("entity_type") entityType: String?, @Field("session_hash") sessionHash: String?, @Field("lang") lang: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @POST("desk/phone_sms")
    suspend fun deskPhoneSms(@Field("session_hash") sessionHash: String, @Field("lang") lang: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @POST("desk/phone_verify")
    suspend fun deskPhoneVerify(@Field("code") code: String, @Field("session_hash") sessionHash: String, @Field("lang") lang: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/desk/phone_code")
    suspend fun leadDeskPhoneCode(@Field("number") number: String, @Field("entity_type") entityType: String?, @Field("session_hash") sessionHash: String?, @Field("lang") lang: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/desk/phone_sms")
    suspend fun leadDeskPhoneSms(@Field("session_hash") sessionHash: String, @Field("lang") lang: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/desk/phone_verify")
    suspend fun leadDeskPhoneVerify(@Field("code") code: String, @Field("session_hash") sessionHash: String, @Field("lang") lang: String? = null): Map<String, Any?>

    /** Book a Direct Consultation on an enquiry already in (REQ-020): {consultation_id}; answers the same `direct` as desk/enquiry; 409 direct_unavailable. */
    @FormUrlEncoded
    @POST("desk/direct")
    suspend fun deskDirect(@Field("consultation_id") consultationId: Int, @Field("conversation") conversation: String? = null): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/desk/direct")
    suspend fun leadDeskDirect(@Field("consultation_id") consultationId: Int, @Field("conversation") conversation: String? = null): Map<String, Any?>

    /** The desk's fixed lines in Hindi, Punjabi or Hinglish: {data:{lang, lines:{key:text}, pool[], footer}}. */
    @GET("desk/lines")
    suspend fun deskLines(@Query("lang") lang: String): Map<String, Any?>

    @GET("lead/desk/lines")
    suspend fun leadDeskLines(@Query("lang") lang: String): Map<String, Any?>

    // Lex Intelligence before sign-in: two short messages (guest/desk).
    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1", "X-Read-Timeout: 22")
    @POST("guest/desk")
    suspend fun guestDesk(@Field("turns") turns: String, @Field("device") device: String, @Field("desk_v") deskV: Int? = null): Map<String, Any?>

    /** The fixed desk lines with no token (REQ-029): the signed-out box's own English, and hi, pa or hx. */
    @Headers("X-Skip-Auth: 1")
    @GET("guest/desk/lines")
    suspend fun guestDeskLines(@Query("lang") lang: String): Map<String, Any?>

    // --- A lead signed in (owner, 2026-10-20) ---
    // Who they are to the firm now; once the firm has opened their account,
    // {role: client, client: {token, client_id, contact_id, …}}.
    @GET("lead/me")
    suspend fun leadMe(): Map<String, Any?>

    // The desk for a lead: the same calls, the lead's address in place of a contact's.
    @GET("lead/desk")
    suspend fun leadDesk(): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Read-Timeout: 22")
    @POST("lead/desk/check")
    suspend fun leadDeskCheck(@Field("text") text: String, @Field("conversation") conversation: String? = null, @Field("lang") lang: String? = null,
                              @Field("desk_v") deskV: Int? = null, @Field("insist") insist: Int? = null, @Field("consult_wish") consultWish: Int? = null,
                              @Field("route_ctx") routeCtx: String? = null, @Field("route_last") routeLast: String? = null): Map<String, Any?>

    @Multipart
    @POST("lead/desk/enquiry")
    suspend fun leadDeskEnquiry(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/desk/pay")
    suspend fun leadDeskPay(@Field("session_hash") sessionHash: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/desk/discard")
    suspend fun leadDeskDiscard(@Field("session_hash") sessionHash: String): Map<String, Any?>

    // The website's own funnel endpoints (lexon/api/funnel/*), which take a
    // lead's token as the identity they would take from Google: My Enquiries,
    // a matter's thread, a reply. Absolute URLs, beside the API's.
    @POST
    suspend fun funnelMySessions(@Url url: String): Map<String, Any?>

    @POST
    suspend fun funnelThread(@Url url: String): Map<String, Any?>

    @FormUrlEncoded
    @POST
    suspend fun funnelReply(@Url url: String, @Field("message") message: String): Map<String, Any?>

    // The website's Agreement Check for a lead: its terms, then start (the
    // lead's token is the identity), consent and the upload, on the session.
    @GET
    suspend fun funnelDetails(@Url url: String): Map<String, Any?>

    @POST
    suspend fun funnelStart(@Url url: String): Map<String, Any?>

    @FormUrlEncoded
    @POST
    suspend fun funnelConsent(@Url url: String, @Field("consent") consent: String = "1"): Map<String, Any?>

    @Multipart
    @POST
    suspend fun funnelIntake(@Url url: String, @Part parts: List<MultipartBody.Part>): Map<String, Any?>

    // A lead opens a client account (lead/onboarding): the website's registration.
    // --- Counsel registration for a lead (REQ-010): customers_api/v1/lead/counsel* (a lead's token) ---

    /** {data:{outcome new|client|counsel|pending|rejected|staff, message, note, registration_id, started, reopened, review_note, documents[], all_uploaded, phone, codes, form}} */
    @GET("lead/counsel")
    suspend fun counselMe(): Map<String, Any?>

    /** new: start a draft; rejected: reopen for correction; any other outcome: 409 code outcome_<x>. */
    @FormUrlEncoded
    @POST("lead/counsel/begin")
    suspend fun counselBegin(@Field("go") go: String = "1"): Map<String, Any?>

    /** document_type bar_council_id | pan; read as it uploads (up to two minutes). */
    @Multipart
    @Headers("X-Long-Call: 1")
    @POST("lead/counsel/document")
    suspend fun counselDocument(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/counsel/remove")
    suspend fun counselRemove(@Field("document_type") type: String): Map<String, Any?>

    /** What was read (fixed) and what to type: full_name, name_locked, enrollment_number, number_locked, state_bar_council, enrollment_date, pan_number, pan_locked, state, states[], unread[]. */
    @GET("lead/counsel/review")
    suspend fun counselReview(): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/counsel/review")
    suspend fun counselReviewSave(@FieldMap fields: Map<String, String>): Map<String, Any?>

    /** REQ-117: the Bar Council roll's answer for the number (enrol_prefix, enrol_number, enrol_suffix, enrol_year): {data:{parsed, match|null, claimed, list}}; 422 bad_number, 429 rate_limited. */
    @FormUrlEncoded
    @POST("lead/counsel/roll")
    suspend fun counselRoll(@FieldMap fields: Map<String, String>): Map<String, Any?>

    /** step = request | status | sms | verify. */
    @FormUrlEncoded
    @POST("lead/counsel/phone/{step}")
    suspend fun counselPhone(@Path("step") step: String, @FieldMap fields: Map<String, String>): Map<String, Any?>

    /** terms=1, phonenumber: the Counsel workspace opens at once; the answer carries the client token to switch to. */
    @FormUrlEncoded
    @POST("lead/counsel/submit")
    suspend fun counselSubmit(@FieldMap fields: Map<String, String>): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/counsel/discard")
    suspend fun counselDiscard(@Field("go") go: String = "1"): Map<String, Any?>

    // --- Add / Remove Counsel Workspace for a signed-in client (REQ-010): customers_api/v1/workspace* ---

    /** {data:{items[], choose, counsel_only, eligible, reason, draft:{standing}}} */
    @GET("workspace")
    suspend fun workspaceList(): Map<String, Any?>

    @FormUrlEncoded
    @POST("workspace/begin")
    suspend fun workspaceBegin(@Field("go") go: String = "1"): Map<String, Any?>

    @Multipart
    @Headers("X-Long-Call: 1")
    @POST("workspace/document")
    suspend fun workspaceDocument(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    @GET("workspace/review")
    suspend fun workspaceReview(): Map<String, Any?>

    /** REQ-085 W8: takes one document off the Add Counsel draft; answers the draft's standing (as workspace/document). */
    @FormUrlEncoded
    @POST("workspace/document/remove")
    suspend fun workspaceDocumentRemove(@Field("document_type") type: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("workspace/review")
    suspend fun workspaceReviewSave(@FieldMap fields: Map<String, String>): Map<String, Any?>

    /** REQ-117: as lead/counsel/roll, for a signed-in client. */
    @FormUrlEncoded
    @POST("workspace/roll")
    suspend fun workspaceRoll(@FieldMap fields: Map<String, String>): Map<String, Any?>

    @FormUrlEncoded
    @POST("workspace/submit")
    suspend fun workspaceSubmit(@FieldMap fields: Map<String, String>): Map<String, Any?>

    @FormUrlEncoded
    @POST("workspace/discard")
    suspend fun workspaceDiscard(@Field("go") go: String = "1"): Map<String, Any?>

    /** Removes the Counsel workspace (not a document). */
    @FormUrlEncoded
    @POST("workspace/remove")
    suspend fun workspaceRemove(@Field("go") go: String = "1"): Map<String, Any?>

    // --- Verify Your Account (REQ-116): the certificate of an open Counsel workspace ---

    /** {data:{verification:{state unverified|in_review|verified, title, message, certificate, pan, needs{certificate, pan}}|null}} */
    @GET("workspace/certificate")
    suspend fun certificateState(): Map<String, Any?>

    /** document (file): read as it uploads; {data:{standing:{documents[]}}} (up to two minutes). */
    @Multipart
    @Headers("X-Long-Call: 1")
    @POST("workspace/certificate")
    suspend fun certificateUpload(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    /** Sends the certificate read above for review (In Review); REQ-116 A4: with pan_number (alone when the certificate is on file). 422 pan | pan_taken on field pan_number. */
    @FormUrlEncoded
    @POST("workspace/certificate/send")
    suspend fun certificateSend(@Field("pan_number") pan: String? = null, @Field("go") go: String = "1"): Map<String, Any?>

    /** Takes the certificate back (also drops an unsent one). */
    @FormUrlEncoded
    @POST("workspace/certificate/remove")
    suspend fun certificateRemove(@Field("go") go: String = "1"): Map<String, Any?>

    @GET("lead/onboarding")
    suspend fun leadOnboarding(): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/onboarding/begin")
    suspend fun leadOnboardingBegin(@Field("entity_type") entityType: String): Map<String, Any?>

    @Multipart
    @Headers("X-Long-Call: 1")
    @POST("lead/onboarding/document")
    suspend fun leadOnboardingDocument(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/onboarding/remove")
    suspend fun leadOnboardingRemove(@Field("document_type") type: String): Map<String, Any?>

    @GET("lead/onboarding/review")
    suspend fun leadOnboardingReview(): Map<String, Any?>

    @FormUrlEncoded
    @POST("lead/onboarding/submit")
    suspend fun leadOnboardingSubmit(@FieldMap fields: Map<String, String>): Map<String, Any?>

    /** A registration the firm sent back, opened again to be corrected. */
    @POST("lead/onboarding/reopen")
    suspend fun leadOnboardingReopen(): Map<String, Any?>

    /** The registrant's mobile, confirmed by a code: request (number) | status | sms | verify (code). */
    @FormUrlEncoded
    @POST("lead/onboarding/phone/{step}")
    suspend fun leadOnboardingPhone(@Path("step") step: String, @FieldMap fields: Map<String, String>): Map<String, Any?>


    /** The Legum Lex site's public notice tracker (cases/landing/ajax_track), by its own URL. */
    @FormUrlEncoded
    @Headers("X-Skip-Auth: 1")
    @POST
    suspend fun trackNotice(@Url url: String, @Field("reference") reference: String): Map<String, Any?>

    // --- The advocate's Daily Board (REQ-008): customers_api/v1/board/*, behind
    // the server's switch (404 board_off) and permission 11 (403). Loose maps,
    // parsed in feature/board/BoardModels.kt.

    @GET("board/summary")
    suspend fun boardSummary(): Map<String, Any?>

    @GET("board/today")
    suspend fun boardToday(): Map<String, Any?>

    @POST("board/cases/{id}/date/accept")
    suspend fun boardDateAccept(@Path("id") id: String): Map<String, Any?>

    @GET("board/day")
    suspend fun boardDay(@Query("date") date: String): Map<String, Any?>

    /** REQ-038 038.4: each day's list from..to (at most 31 days), {from, to, max_days, days [{date, items, counts}]}; 422 range when backwards. */
    @GET("board/range")
    suspend fun boardRange(@Query("from") from: String, @Query("to") to: String): Map<String, Any?>

    /** REQ-038 038.4: one PDF of the range, a page per day that has cases. */
    @Headers("X-Long-Call: 1")
    @GET("board/sheet")
    suspend fun boardRangeSheet(@Query("from") from: String, @Query("to") to: String): ResponseBody

    @Multipart
    @Headers("X-Long-Call: 1")
    @POST("board/import")
    suspend fun boardImport(@Part parts: List<MultipartBody.Part>): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Long-Call: 1")
    @POST("board/import/confirm")
    suspend fun boardImportConfirm(@Field("import_id") importId: String): Map<String, Any?>

    @GET("board/cases")
    suspend fun boardCases(
        @Query("q") q: String = "",
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("order") order: String = "next",
        // REQ-038 038.5 (additive): null leaves a filter out.
        @Query("filter") filter: String? = null,
        @Query("court") court: String? = null,
        @Query("folder") folder: String? = null,
        @Query("tag") tag: Int? = null,
    ): Map<String, Any?>

    /** REQ-038 038.2/038.3: {record_loaded, hearings (each with its orders), orders}. */
    @GET("board/cases/{id}/orders")
    suspend fun boardOrders(@Path("id") id: Int): Map<String, Any?>

    /** One order's copy from eCourts, charged once ({charged, balance, order}); synchronous, up to a minute. */
    @Headers("X-Long-Call: 1")
    @POST("board/cases/{id}/orders/{oid}/fetch")
    suspend fun boardOrderFetch(@Path("id") id: Int, @Path("oid") oid: Int): Map<String, Any?>

    /** REQ-051 D4, Fetch Again From Court: the court's copy again at the order price, replacing the kept one ({charged, balance, order}, as .../fetch). */
    @Headers("X-Long-Call: 1")
    @POST("board/cases/{id}/orders/{oid}/refetch")
    suspend fun boardOrderRefetch(@Path("id") id: Int, @Path("oid") oid: Int): Map<String, Any?>

    /** The kept copy (a PDF); 404 until fetched. */
    @GET("board/cases/{id}/orders/{oid}/file")
    suspend fun boardOrderFile(@Path("id") id: Int, @Path("oid") oid: Int): ResponseBody

    /** Every kept, unsealed copy as one PDF; free. The ids left out are in the X-Orders-Left-Out header. */
    @Headers("X-Long-Call: 1")
    @GET("board/cases/{id}/orders/combined")
    suspend fun boardOrdersCombined(@Path("id") id: Int): retrofit2.Response<ResponseBody>

    /** REQ-038 038.6: {text}, the case summary to share (no link, no note). */
    @GET("board/cases/{id}/share")
    suspend fun boardCaseShare(@Path("id") id: Int): Map<String, Any?>

    /** REQ-038 038.1: the counsel's alerts, newest first: {items [{id, kind, ref, title, body, data, at}]}. */
    @GET("board/alerts")
    suspend fun boardAlerts(@Query("limit") limit: Int = 50): Map<String, Any?>

    /** REQ-087 A6: mark the alerts read (all, or comma-separated [ids]); {data{unread}}. */
    @FormUrlEncoded
    @POST("board/alerts/read")
    suspend fun boardAlertsRead(@Field("ids") ids: String? = null): Map<String, Any?>

    /** REQ-087 A2: the Beams token for this contact ("contact-{id}"); 403 not_yours, 503 push_held / push_off. */
    @GET("push/beams_token")
    suspend fun pushBeamsToken(@Query("user_id") userId: String): Map<String, Any?>

    /** REQ-038 038.5: {counts, courts, folders, tags} for the Cases filters. */
    @GET("board/filters")
    suspend fun boardFilters(): Map<String, Any?>

    /** Add a folder or tag ([kind] folders|tags). */
    @FormUrlEncoded
    @POST("board/{kind}")
    suspend fun boardLabelAdd(@Path("kind") kind: String, @Field("name") name: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("board/{kind}/{id}")
    suspend fun boardLabelRename(@Path("kind") kind: String, @Path("id") id: Int, @Field("name") name: String): Map<String, Any?>

    @POST("board/{kind}/{id}/delete")
    suspend fun boardLabelDelete(@Path("kind") kind: String, @Path("id") id: Int): Map<String, Any?>

    /** File a case: folder_id 0 is no folder; tag_ids comma-separated, "" for none (a repeated field would reach PHP as its last value only). */
    @FormUrlEncoded
    @POST("board/cases/{id}/labels")
    suspend fun boardCaseLabels(@Path("id") id: Int, @Field("folder_id") folderId: Int, @Field("tag_ids") tagIds: String): Map<String, Any?>

    @GET("board/cases/{id}")
    suspend fun boardCase(@Path("id") id: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("board/cases")
    suspend fun boardCaseAdd(@FieldMap fields: Map<String, String>): Map<String, Any?>

    @FormUrlEncoded
    @POST("board/cases/{id}")
    suspend fun boardCaseEdit(@Path("id") id: String, @FieldMap fields: Map<String, String>): Map<String, Any?>

    @DELETE("board/cases/{id}")
    suspend fun boardCaseRemove(@Path("id") id: String): Map<String, Any?>

    /** Update From Court (4 credits). */
    @Headers("X-Long-Call: 1")
    @POST("board/cases/{id}/read")
    suspend fun boardCaseRead(@Path("id") id: String): Map<String, Any?>

    /** Add By CNR (4 credits). */
    /** Gives a hand-added case its CNR. Free; no eCourts read. */
    @FormUrlEncoded
    @POST("board/cases/{id}/cnr")
    suspend fun boardCaseAddCnr(@Path("id") id: String, @Field("cnr") cnr: String): Map<String, Any?>

    /** Add By CNR, step one (4 credits, taken here and kept if the counsel then says Not This Case): the case as eCourts shows it, and a lookup_id. */
    @FormUrlEncoded
    @Headers("X-Long-Call: 1")
    @POST("board/cases/cnr/lookup")
    suspend fun boardCnrLookup(@Field("cnr") cnr: String): Map<String, Any?>

    /** Add By Case Number (REQ-109): the courts (Punjab, Haryana, Chandigarh; the counsel's own first) and the case types, both searchable. */
    @GET("board/courts")
    suspend fun boardCourts(@Query("q") q: String): Map<String, Any?>

    /** REQ-109 A1 (free, never calls eCourts): the typed number read into type, number and year, the types to pick from, and the courts that hear the type (diary first). */
    @GET("board/case_number/suggest")
    suspend fun boardCaseNumberSuggest(@Query("q") q: String, @Query("type") type: String, @Query("court") court: String, @Query("cq") cq: String, @Query("district") district: String? = null, @Query("high") high: Int? = null): Map<String, Any?>

    @GET("board/case_types")
    suspend fun boardCaseTypes(@Query("q") q: String): Map<String, Any?>

    /** A search of eCourts by court, case type, number and year (0.6 credit by a tally; a repeat within a day is free). Can take up to a minute. */
    @FormUrlEncoded
    @Headers("X-Long-Call: 1")
    @POST("board/cases/search")
    suspend fun boardCaseSearch(@Field("court") court: String?, @Field("case_type") caseType: String, @Field("number") number: String, @Field("year") year: String, @Field("district") district: String? = null): Map<String, Any?>

    /** Add By CNR, step two (free): adds the case found by lookup_id (lookups last 2 hours). */
    @FormUrlEncoded
    @POST("board/cases/cnr/confirm")
    suspend fun boardCnrConfirm(@Field("lookup_id") lookupId: String): Map<String, Any?>

    /** Set Next Date on a case with no CNR (a hand case); a case with a CNR is refused 422 next_date. */
    @FormUrlEncoded
    @POST("board/cases/{id}/date/correct")
    suspend fun boardDateCorrect(@Path("id") id: String, @Field("next_date") nextDate: String): Map<String, Any?>

    @FormUrlEncoded
    @Headers("X-Long-Call: 1")
    @POST("board/cases/cnr")
    suspend fun boardCaseByCnr(@Field("cnr") cnr: String): Map<String, Any?>

    /** The cause list's PDF for a day in the counsel's own format. The caller closes the body. */
    @Streaming
    @GET("board/sheet")
    suspend fun boardSheet(@Query("date") date: String): ResponseBody

    /** The counsel's Home: profile, specialty score and four tiles. */
    @GET("board/home")
    suspend fun boardHome(): Map<String, Any?>

    /** The number of cases listed on each of n days from a date (zeros included). */
    @GET("board/days")
    suspend fun boardDays(@Query("from") from: String, @Query("n") n: Int = 7): Map<String, Any?>

    /** myCases.txt, the full list as text. The caller closes the body. */
    @Streaming
    @GET("board/export")
    suspend fun boardExport(): ResponseBody

    @GET("board/credits")
    suspend fun boardCredits(@Query("limit") limit: Int = 100): Map<String, Any?>

    /** A page of the credits history: {data:{total, items[]}}, items as in credits.history. */
    @GET("board/credits/history")
    suspend fun boardCreditsHistory(@Query("limit") limit: Int, @Query("offset") offset: Int, @Query("grouped") grouped: Int = 0): Map<String, Any?>

    /** Pay first: the gateway's order and a hosted pay page (pay_url), no invoice until the payment is made. */
    @FormUrlEncoded
    @POST("board/credits/checkout")
    suspend fun boardCreditsCheckout(@Field("pack") pack: String, @Field("credits") credits: Int? = null): Map<String, Any?>   // credits: only for pack custom (REQ-103 A1); null is not sent

    /** Where a pay-first order stands: pending, paid, expired or flagged. */
    @GET("board/credits/order")
    suspend fun boardCreditsOrder(@Query("order") order: String): Map<String, Any?>

    /** REQ-118: cancel a trial, admin or website plan (a Play plan: 409 cancel_in_play). */
    @POST("board/plan/cancel")
    suspend fun boardPlanCancel(): Map<String, Any?>

    /** REQ-144: turn the court checks on again with credits, after a plan has ended. 402 insufficient_credits. */
    @POST("board/plan/checks")
    suspend fun boardPlanChecks(): Map<String, Any?>

    /** REQ-144: whether the High Court is offered, its case types and what adding costs now. An older server answers 404. */
    @GET("board/high_court")
    suspend fun boardHighCourt(): Map<String, Any?>

    /** REQ-144: the court is asked while the call is open (up to a minute; the server's limit is under 90 seconds). */
    @FormUrlEncoded
    @Headers("X-Read-Timeout: 95")
    @POST("board/high_court/find")
    suspend fun boardHighCourtFind(@Field("case_type") caseType: String, @Field("number") number: String, @Field("year") year: String): Map<String, Any?>

    @FormUrlEncoded
    @POST("board/high_court/confirm")
    suspend fun boardHighCourtConfirm(@Field("lookup_id") lookupId: String): Map<String, Any?>

    /** REQ-118: a Google Play plan purchase for the server to verify and acknowledge. 409 plan_other_source, 422 play_invalid, 403 not_counsel. */
    @FormUrlEncoded
    @POST("board/plan/play")
    suspend fun boardPlanPlay(@Field("product_id") productId: String, @Field("base_plan_id") basePlanId: String, @Field("purchase_token") token: String): Map<String, Any?>
}
