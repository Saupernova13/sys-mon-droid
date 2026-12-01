package com.raavivi.sysmon.core.net

import com.raavivi.sysmon.core.model.ClearResponse
import com.raavivi.sysmon.core.model.JellyfinConfig
import com.raavivi.sysmon.core.model.JellyfinConfigPatch
import com.raavivi.sysmon.core.model.JellyfinStreamsResponse
import com.raavivi.sysmon.core.model.JellyfinTestBody
import com.raavivi.sysmon.core.model.JellyfinTestResponse
import com.raavivi.sysmon.core.model.AutoFixReplyBody
import com.raavivi.sysmon.core.model.AutoFixResponse
import com.raavivi.sysmon.core.model.DroidUpdateResponse
import com.raavivi.sysmon.core.model.WatchdogEventsResponse
import com.raavivi.sysmon.core.model.WatchdogPauseBody
import com.raavivi.sysmon.core.model.WatchdogStatus
import com.raavivi.sysmon.core.model.WatchdogTarget
import com.raavivi.sysmon.core.model.WaAvatarsRefreshReq
import com.raavivi.sysmon.core.model.WaAvatarsRefreshResponse
import com.raavivi.sysmon.core.model.WaDelete
import com.raavivi.sysmon.core.model.WaEdit
import com.raavivi.sysmon.core.model.WaForward
import com.raavivi.sysmon.core.model.WaLatestReq
import com.raavivi.sysmon.core.model.WaLocalPinReq
import com.raavivi.sysmon.core.model.WaChatNameReq
import com.raavivi.sysmon.core.model.WaChatNameResponse
import com.raavivi.sysmon.core.model.WaMarkRead
import com.raavivi.sysmon.core.model.WaReact
import com.raavivi.sysmon.core.model.DrivesResponse
import com.raavivi.sysmon.core.model.Favorite
import com.raavivi.sysmon.core.model.FavoriteBody
import com.raavivi.sysmon.core.model.FeaturePatch
import com.raavivi.sysmon.core.model.FeaturesResponse
import com.raavivi.sysmon.core.model.FileProperties
import com.raavivi.sysmon.core.model.FindMeCommandResponse
import com.raavivi.sysmon.core.model.FindMeDevice
import com.raavivi.sysmon.core.model.FindMeDevicesResponse
import com.raavivi.sysmon.core.model.FindMeGeocodeResponse
import com.raavivi.sysmon.core.model.FindMeHistoryResponse
import com.raavivi.sysmon.core.model.FindMePairBody
import com.raavivi.sysmon.core.model.FindMePairResponse
import com.raavivi.sysmon.core.model.FindMePatchBody
import com.raavivi.sysmon.core.model.FolderSize
import com.raavivi.sysmon.core.model.ArchiveCaps
import com.raavivi.sysmon.core.model.ArchiveEntryBody
import com.raavivi.sysmon.core.model.ArchiveListBody
import com.raavivi.sysmon.core.model.ArchiveListResponse
import com.raavivi.sysmon.core.model.FsCopyBody
import com.raavivi.sysmon.core.model.FsJob
import com.raavivi.sysmon.core.model.FsJobList
import com.raavivi.sysmon.core.model.FsJobStartBody
import com.raavivi.sysmon.core.model.FsJobStarted
import com.raavivi.sysmon.core.model.FsListResponse
import com.raavivi.sysmon.core.model.FsMkdirBody
import com.raavivi.sysmon.core.model.FsMoveBody
import com.raavivi.sysmon.core.model.FsReadResponse
import com.raavivi.sysmon.core.model.FsRenameBody
import com.raavivi.sysmon.core.model.FsWriteBody
import com.raavivi.sysmon.core.model.HistoryRangeResponse
import com.raavivi.sysmon.core.model.HistoryRecentResponse
import com.raavivi.sysmon.core.model.KillBody
import com.raavivi.sysmon.core.model.KillPrepareBody
import com.raavivi.sysmon.core.model.KillPrepareResponse
import com.raavivi.sysmon.core.model.LoginRequest
import com.raavivi.sysmon.core.model.LoginResponse
import com.raavivi.sysmon.core.model.ModelLogMeta
import com.raavivi.sysmon.core.model.ModelLogResponse
import com.raavivi.sysmon.core.model.OkResponse
import com.raavivi.sysmon.core.model.PowerActionResponse
import com.raavivi.sysmon.core.model.PowerCalendarResponse
import com.raavivi.sysmon.core.model.PowerDevicesBody
import com.raavivi.sysmon.core.model.PowerDevicesResponse
import com.raavivi.sysmon.core.model.PowerHistoryResponse
import com.raavivi.sysmon.core.model.PowerReading
import com.raavivi.sysmon.core.model.PowerSchedulesBody
import com.raavivi.sysmon.core.model.PowerSchedulesResponse
import com.raavivi.sysmon.core.model.PushRegisterBody
import com.raavivi.sysmon.core.model.PushRegisterResponse
import com.raavivi.sysmon.core.model.PushStatusResponse
import com.raavivi.sysmon.core.model.RecycleClearResponse
import com.raavivi.sysmon.core.model.RecycleListResponse
import com.raavivi.sysmon.core.model.RecycleRestoreBody
import com.raavivi.sysmon.core.model.SmartResponse
import com.raavivi.sysmon.core.model.RefreshResponse
import com.raavivi.sysmon.core.model.RelayBody
import com.raavivi.sysmon.core.model.RelayResponse
import com.raavivi.sysmon.core.model.SearchBackend
import com.raavivi.sysmon.core.model.SearchResponse
import com.raavivi.sysmon.core.model.StatusResponse
import com.raavivi.sysmon.core.model.SystemSnapshot
import com.raavivi.sysmon.core.model.VerifyResponse
import com.raavivi.sysmon.core.model.VersionInfo
import com.raavivi.sysmon.core.model.WaBackfill
import com.raavivi.sysmon.core.model.WaChatsResponse
import com.raavivi.sysmon.core.model.WaContactsResponse
import com.raavivi.sysmon.core.model.WaMessagesResponse
import com.raavivi.sysmon.core.model.WaPinReq
import com.raavivi.sysmon.core.model.WaSendText
import com.raavivi.sysmon.core.model.WaStatus
import com.raavivi.sysmon.core.model.WaCardDetail
import com.raavivi.sysmon.core.model.WaCardSettings
import com.raavivi.sysmon.core.model.WaCardSettingsPatch
import com.raavivi.sysmon.core.model.WaManualCardReq
import com.raavivi.sysmon.core.model.WaManualJob
import com.raavivi.sysmon.core.model.WaAskEnvelope
import com.raavivi.sysmon.core.model.WaAskReq
import com.raavivi.sysmon.core.model.WaAskStatus
import com.raavivi.sysmon.core.model.WaManualJobResponse
import com.raavivi.sysmon.core.model.WaChatSearchResponse
import com.raavivi.sysmon.core.model.WaChatSearchStatus
import com.raavivi.sysmon.core.model.WaPickCounts
import com.raavivi.sysmon.core.model.WaPickReq
import com.raavivi.sysmon.core.model.WaTagSuggestResponse
import com.raavivi.sysmon.core.model.WaTagsReq
import com.raavivi.sysmon.core.model.WaTagsResponse
import com.raavivi.sysmon.core.model.WaRunResponse
import com.raavivi.sysmon.core.model.WaSearchResponse
import com.raavivi.sysmon.core.model.WaSimilarResponse
import com.raavivi.sysmon.core.model.WaTimelineResponse
import com.raavivi.sysmon.core.model.CiCardEdit
import com.raavivi.sysmon.core.model.CiCardFull
import com.raavivi.sysmon.core.model.CiCardsPage
import com.raavivi.sysmon.core.model.CiEditOptions
import com.raavivi.sysmon.core.model.CiFamiliesPage
import com.raavivi.sysmon.core.model.CiMessagesWire
import com.raavivi.sysmon.core.model.CiNodeDetail
import com.raavivi.sysmon.core.model.CiNodesPage
import com.raavivi.sysmon.core.model.CiOverview
import com.raavivi.sysmon.core.model.CiStorage
import com.raavivi.sysmon.core.model.LexEntry
import com.raavivi.sysmon.core.model.LexEntryPutReq
import com.raavivi.sysmon.core.model.LexEntryReq
import com.raavivi.sysmon.core.model.LexRejected
import com.raavivi.sysmon.core.model.LexTermReq
import com.raavivi.sysmon.core.model.Lexicon
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.SmartTagLabelReq
import com.raavivi.sysmon.core.model.SmartTagList
import com.raavivi.sysmon.core.model.SmartTagPutReq
import com.raavivi.sysmon.core.model.SmartTagReq
import com.raavivi.sysmon.core.model.StCandidates
import com.raavivi.sysmon.core.model.StPage
import com.raavivi.sysmon.core.model.StorylineBuildReply
import com.raavivi.sysmon.core.model.StorylineEpisodes
import com.raavivi.sysmon.core.model.StorylineList
import com.raavivi.sysmon.core.model.StorylineRebuildReq
import com.raavivi.sysmon.core.model.StorylineRenameReq
import com.raavivi.sysmon.core.model.Storyline
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.PUT
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * The full sys-mon REST surface (per `docs/API.md`). WebSocket streams are handled
 * separately in [ApiProvider] / [WsStream] because OkHttp's WS API is used directly.
 */
interface ApiService {

    // ── Auth ──────────────────────────────────────────────────────────────────
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @GET("auth/verify")
    suspend fun verify(): VerifyResponse

    /** Slide the session forward: a fresh token with a full TTL. Lets the
     *  home-screen widgets outlive the 72-hour default with the app closed. */
    @POST("auth/refresh")
    suspend fun refreshToken(): RefreshResponse

    @POST("auth/logout")
    suspend fun logout(): OkResponse

    @POST("auth/logout-all")
    suspend fun logoutAll(): OkResponse

    @GET("api/version")
    suspend fun version(): VersionInfo

    // ── Features / settings ─────────────────────────────────────────────────────
    @GET("api/features")
    suspend fun features(): FeaturesResponse

    @POST("api/settings")
    suspend fun updateSettings(@Body patch: FeaturePatch): FeaturesResponse

    // ── Stats / history ────────────────────────────────────────────────────────
    @GET("api/snapshot")
    suspend fun snapshot(): SystemSnapshot

    @GET("api/history/recent")
    suspend fun historyRecent(@Query("seconds") seconds: Int = 600): HistoryRecentResponse

    @GET("api/history")
    suspend fun historyRange(
        @Query("start") start: Double,
        @Query("end") end: Double,
        @Query("limit") limit: Int = 5000,
        @Query("include_processes") includeProcesses: Boolean = false,
    ): HistoryRangeResponse

    @POST("api/history/backup")
    suspend fun historyBackup(): OkResponse

    // ── Power usage (smart plug) ─────────────────────────────────────────────────
    @GET("api/power-usage")
    suspend fun powerUsage(): PowerReading

    @GET("api/power-usage/history")
    suspend fun powerHistory(
        @Query("start") start: Double? = null,
        @Query("end") end: Double? = null,
        @Query("target_points") targetPoints: Int = 600,
        /** Plug id to filter to; null/"all" means the aggregate. */
        @Query("plug") plug: String? = null,
        /** Forces the bucket width (epoch-aligned); an older server ignores it. */
        @Query("bucket_s") bucketS: Long? = null,
    ): PowerHistoryResponse

    /** Month rollup for the calendar view; `month` is `YYYY-MM` (blank = now),
     *  `plug` null/"all" is the aggregate across every device. */
    @GET("api/power-usage/calendar")
    suspend fun powerCalendar(
        @Query("month") month: String? = null,
        @Query("plug") plug: String? = null,
    ): PowerCalendarResponse

    /** Switch one smart plug's relay. Admin only; state-aware on the server. */
    @POST("api/power/devices/{id}/relay")
    suspend fun setPlugRelay(@Path("id") id: String, @Body body: RelayBody): RelayResponse

    // ── Plug configuration (device manager + schedules) ──────────────────────────

    /** Every configured plug with its alert/protection flags. Readable by any
     *  signed-in user; only admins may POST it back. */
    @GET("api/power/devices")
    suspend fun powerDevices(): PowerDevicesResponse

    /** Replaces the whole device list — send every device, not just the edits. */
    @POST("api/power/devices")
    suspend fun setPowerDevices(@Body body: PowerDevicesBody): PowerDevicesResponse

    /** On/off windows for every plug (filter by `plug` client-side). */
    @GET("api/power/schedules")
    suspend fun powerSchedules(): PowerSchedulesResponse

    /** Replaces every window belonging to one plug; other plugs are untouched. */
    @POST("api/power/schedules")
    suspend fun setPowerSchedules(@Body body: PowerSchedulesBody): PowerSchedulesResponse

    // ── Push notifications (FCM) ─────────────────────────────────────────────────
    @GET("api/push/status")
    suspend fun pushStatus(): PushStatusResponse

    /** Register this device's FCM token so the server can push heater alerts. */
    @POST("api/push/register")
    suspend fun pushRegister(@Body body: PushRegisterBody): PushRegisterResponse

    /** Stop receiving pushes on this device's token. */
    @POST("api/push/unregister")
    suspend fun pushUnregister(@Body body: PushRegisterBody): PushRegisterResponse

    // ── Power / process ──────────────────────────────────────────────────────────
    @POST("api/power/restart")
    suspend fun restart(@Query("force") force: Boolean? = null): PowerActionResponse

    @POST("api/power/shutdown")
    suspend fun shutdown(@Query("force") force: Boolean? = null): PowerActionResponse

    @POST("api/process/kill/prepare")
    suspend fun killPrepare(@Body body: KillPrepareBody): KillPrepareResponse

    @POST("api/process/kill")
    suspend fun kill(@Body body: KillBody): OkResponse

    @POST("api/remote-control")
    suspend fun remoteControl(): StatusResponse

    // ── Files ────────────────────────────────────────────────────────────────────
    @GET("api/fs/list")
    suspend fun fsList(@Query("path") path: String): FsListResponse

    @GET("api/fs/read")
    suspend fun fsRead(@Query("path") path: String): FsReadResponse

    @POST("api/fs/write")
    suspend fun fsWrite(@Body body: FsWriteBody): OkResponse

    @POST("api/fs/copy")
    suspend fun fsCopy(@Body body: FsCopyBody): OkResponse

    @POST("api/fs/move")
    suspend fun fsMove(@Body body: FsMoveBody): OkResponse

    @DELETE("api/fs/delete")
    suspend fun fsDelete(@Query("path") path: String): OkResponse

    @POST("api/fs/rename")
    suspend fun fsRename(@Body body: FsRenameBody): OkResponse

    @POST("api/fs/mkdir")
    suspend fun fsMkdir(@Body body: FsMkdirBody): OkResponse

    // Transfer jobs (admin only; an older host answers 404)
    @POST("api/fs/jobs")
    suspend fun fsJobStart(@Body body: FsJobStartBody): FsJobStarted

    @GET("api/fs/jobs")
    suspend fun fsJobs(): FsJobList

    @GET("api/fs/jobs/{id}")
    suspend fun fsJob(@Path("id") id: String): FsJob

    @POST("api/fs/jobs/{id}/cancel")
    suspend fun fsJobCancel(@Path("id") id: String): OkResponse

    // Archives (7-Zip on the host)
    @GET("api/fs/archive/caps")
    suspend fun archiveCaps(): ArchiveCaps

    @POST("api/fs/archive/list")
    suspend fun archiveList(@Body body: ArchiveListBody): ArchiveListResponse

    @Streaming
    @POST("api/fs/archive/entry")
    suspend fun archiveEntry(@Body body: ArchiveEntryBody): ResponseBody

    @GET("api/fs/drives")
    suspend fun fsDrives(): DrivesResponse

    @GET("api/fs/properties")
    suspend fun fsProperties(@Query("path") path: String): FileProperties

    @GET("api/fs/folder-size")
    suspend fun fsFolderSize(
        @Query("path") path: String,
        @Query("max_seconds") maxSeconds: Double = 5.0,
    ): FolderSize

    // Recycle bin
    @GET("api/fs/recycle")
    suspend fun recycleList(): RecycleListResponse

    @POST("api/fs/recycle/restore")
    suspend fun recycleRestore(@Body body: RecycleRestoreBody): OkResponse

    @DELETE("api/fs/recycle/item")
    suspend fun recycleDelete(@Query("i_file") iFile: String): OkResponse

    @DELETE("api/fs/recycle/clear")
    suspend fun recycleClear(): RecycleClearResponse

    // S.M.A.R.T. (404 when the widget is off)
    @GET("api/smart")
    suspend fun smart(): SmartResponse

    @POST("api/smart/rescan")
    suspend fun smartRescan(): SmartResponse

    // Search
    @GET("api/fs/search")
    suspend fun fsSearch(
        @Query("q") q: String,
        @Query("root") root: String? = null,
        @Query("ext") ext: String? = null,
        @Query("min_size") minSize: Long? = null,
        @Query("max_size") maxSize: Long? = null,
        @Query("limit") limit: Int = 500,
    ): SearchResponse

    @GET("api/fs/search/backend")
    suspend fun fsSearchBackend(): SearchBackend

    // Favorites
    @GET("api/favorites")
    suspend fun favorites(): List<Favorite>

    @POST("api/favorites")
    suspend fun addFavorite(@Body body: FavoriteBody): OkResponse

    @DELETE("api/favorites")
    suspend fun removeFavorite(@Query("path") path: String): OkResponse

    // ── Model log ──────────────────────────────────────────────────────────────
    @GET("api/models/log")
    suspend fun modelLog(
        @Query("service") service: String? = null,
        @Query("model") model: String? = null,
        @Query("search") search: String? = null,
        @Query("since_ts") sinceTs: Double? = null,
        @Query("before_id") beforeId: Long? = null,
        @Query("limit") limit: Int = 200,
    ): ModelLogResponse

    @GET("api/models/meta")
    suspend fun modelMeta(): ModelLogMeta

    @POST("api/models/clear")
    suspend fun modelClear(): ClearResponse

    // Find Me (admin; every route 404s while the feature is off)────────────
    @GET("api/findme/devices")
    suspend fun findMeDevices(): FindMeDevicesResponse

    @POST("api/findme/pair")
    suspend fun findMePair(@Body body: FindMePairBody): FindMePairResponse

    @PATCH("api/findme/devices/{id}")
    suspend fun findMePatch(@Path("id") id: String, @Body body: FindMePatchBody): FindMeDevice

    @DELETE("api/findme/devices/{id}")
    suspend fun findMeRemove(@Path("id") id: String): OkResponse

    @GET("api/findme/devices/{id}/history")
    suspend fun findMeHistory(
        @Path("id") id: String,
        @Query("start") start: Double? = null,
        @Query("end") end: Double? = null,
        @Query("limit") limit: Int = 2000,
        /** 1 asks for rounded coordinates and whole-number accuracy/altitude/bearing (smaller). */
        @Query("lean") lean: Int? = null,
    ): FindMeHistoryResponse

    @POST("api/findme/devices/{id}/locate")
    suspend fun findMeLocate(@Path("id") id: String): FindMeCommandResponse

    @POST("api/findme/devices/{id}/ring")
    suspend fun findMeRing(@Path("id") id: String): FindMeCommandResponse

    @POST("api/findme/devices/{id}/ring/stop")
    suspend fun findMeRingStop(@Path("id") id: String): FindMeCommandResponse

    @GET("api/findme/geocode")
    suspend fun findMeGeocode(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
    ): FindMeGeocodeResponse

    // ── WhatsApp ─────────────────────────────────────────────────────────────────
    @GET("api/whatsapp/status")
    suspend fun waStatus(): WaStatus

    @GET("api/whatsapp/chats")
    suspend fun waChats(@Query("limit") limit: Int = 100): WaChatsResponse

    @GET("api/whatsapp/timeline")
    suspend fun waTimeline(@Query("chat") chat: String): WaTimelineResponse

    @GET("api/whatsapp/messages")
    suspend fun waMessages(
        @Query("chat") chat: String,
        @Query("limit") limit: Int = 50,
        @Query("before") before: String? = null,
        @Query("after") after: String? = null,
        @Query("asc") asc: Boolean? = null,
    ): WaMessagesResponse

    @GET("api/whatsapp/contacts")
    suspend fun waContacts(
        @Query("q") q: String = "",
        @Query("limit") limit: Int = 100,
    ): WaContactsResponse

    @POST("api/whatsapp/send")
    suspend fun waSend(@Body body: WaSendText): OkResponse

    /** Raw request body = the file bytes (not multipart). Admin only, 100 MiB max. */
    @POST("api/whatsapp/send-media")
    suspend fun waSendMedia(
        @Query("to") to: String,
        @Query("filename") filename: String,
        @Query("caption") caption: String,
        @Body body: RequestBody,
    ): OkResponse

    /** Downloads missing media for the chat's newest messages; can take tens of seconds. */
    @POST("api/whatsapp/latest")
    suspend fun waLatest(@Body body: WaLatestReq): OkResponse

    /** Raw request body = audio bytes in any container; the server transcodes to OGG/Opus. */
    @POST("api/whatsapp/send-voice")
    suspend fun waSendVoice(
        @Query("to") to: String,
        @Query("reply_to") replyTo: String?,
        @Body body: RequestBody,
    ): OkResponse

    @POST("api/whatsapp/pin")
    suspend fun waPin(@Body body: WaPinReq): OkResponse

    /** Pin or unpin a chat in sys-mon's own pin list; wacli and WhatsApp never see these. */
    @POST("api/whatsapp/local-pin")
    suspend fun waLocalPin(@Body body: WaLocalPinReq): OkResponse

    /** Name a chat in sys-mon only; a blank name goes back to WhatsApp's. */
    @POST("api/whatsapp/chat-name")
    suspend fun waChatName(@Body body: WaChatNameReq): WaChatNameResponse

    /** React to a message; an empty emoji removes the reaction. */
    @POST("api/whatsapp/react")
    suspend fun waReact(@Body body: WaReact): OkResponse

    @POST("api/whatsapp/forward")
    suspend fun waForward(@Body body: WaForward): OkResponse

    /** Delete a message: `everyone` revokes one of my sent messages, otherwise it is removed for me. */
    @POST("api/whatsapp/delete")
    suspend fun waDelete(@Body body: WaDelete): OkResponse

    /** Edit one of my sent text messages (server enforces its own age window too). */
    @POST("api/whatsapp/edit")
    suspend fun waEdit(@Body body: WaEdit): OkResponse

    @POST("api/whatsapp/backfill")
    suspend fun waBackfill(@Body body: WaBackfill): OkResponse

    @POST("api/whatsapp/mark-read")
    suspend fun waMarkRead(@Body body: WaMarkRead): OkResponse

    @POST("api/whatsapp/avatars/refresh")
    suspend fun waAvatarsRefresh(@Body body: WaAvatarsRefreshReq): WaAvatarsRefreshResponse

    /** Keyword search over every chat, or one chat when [chat] is set; the query is private (see LogRules). */
    @GET("api/whatsapp/search")
    suspend fun waSearch(
        @Query("q") q: String,
        @Query("chat") chat: String? = null,
        @Query("from_me") fromMe: Boolean? = null,
        @Query("media") media: String? = null,
        @Query("since") since: Long? = null,
        @Query("until") until: Long? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int? = null,
    ): WaSearchResponse

    @GET("api/whatsapp/search/days")
    suspend fun waSearchDays(@Query("q") q: String, @Query("chat") chat: String): WaTimelineResponse

    @GET("api/whatsapp/chat-search/status")
    suspend fun waChatSearchStatus(): WaChatSearchStatus

    @POST("api/whatsapp/chat-search/index")
    suspend fun waChatSearchIndex(): WaRunResponse

    @POST("api/whatsapp/chat-search/cards/run")
    suspend fun waChatSearchCardsRun(): WaRunResponse

    @POST("api/whatsapp/chat-search/cards/stop")
    suspend fun waChatSearchCardsStop(): WaRunResponse

    /** A [Response]: a 400 carries its reason as a plain string (see the repository). */
    @GET("api/whatsapp/chat-search/cards/settings")
    suspend fun waCardSettings(@Query("probe") probe: String? = null): Response<WaCardSettings>

    @PUT("api/whatsapp/chat-search/cards/settings")
    suspend fun waCardSettingsSave(@Body body: WaCardSettingsPatch): Response<WaCardSettings>

    /** A [Response], not a bare body: a 503 still carries the usable word-only results (see the repository). */
    @GET("api/whatsapp/chat-search")
    suspend fun waChatSearch(
        @Query("q") q: String,
        @Query("limit") limit: Int = 20,
        /** Up to 5 theme names, comma-separated; null (no theme picked) leaves the URL unchanged. */
        @Query("facets") facets: String? = null,
        /** Up to 5 smart tag ids, comma-separated; null (none picked) leaves the URL unchanged. */
        @Query("tags") tags: String? = null,
        /** Up to 5 storyline ids, comma-separated; null (none picked) leaves the URL unchanged. */
        @Query("storylines") storylines: String? = null,
        /** "deep" asks for the careful reading of the query; null (instant) leaves the URL unchanged. */
        @Query("mode") mode: String? = null,
    ): Response<WaChatSearchResponse>

    /** A result's full topic card; 404 when it has none. */
    @GET("api/whatsapp/chat-search/card")
    suspend fun waChatSearchCard(@Query("node") node: Long): WaCardDetail

    /** The conversations most like [node]; a [Response] so a 404's reason (off, or no vector yet) can be read. */
    @GET("api/whatsapp/chat-search/similar")
    suspend fun waChatSearchSimilar(@Query("node") node: Long, @Query("limit") limit: Int = 8): Response<WaSimilarResponse>

    /** A result's full topic card by its card id (a tag result whose topic node is gone); 404 when it has none. */
    @GET("api/whatsapp/chat-search/card")
    suspend fun waChatSearchCardById(@Query("card") card: Long): WaCardDetail

    /** Ask (#316). [Response]s, so an error body (a 409's running job, a 400's reason) is read in one place; the question is only ever in the POST body. */
    @GET("api/whatsapp/chat-search/ask")
    suspend fun waAskStatus(): Response<WaAskStatus>

    @POST("api/whatsapp/chat-search/ask")
    suspend fun waAskStart(@Body body: WaAskReq): Response<WaAskEnvelope>

    @GET("api/whatsapp/chat-search/ask/{id}")
    suspend fun waAskJob(@Path("id") id: Long): Response<WaAskEnvelope>

    @DELETE("api/whatsapp/chat-search/ask/{id}")
    suspend fun waAskCancel(@Path("id") id: Long): Response<WaAskEnvelope>

    /** Ask for a card over picked messages; 202 with the job. Failures carry a status and the envelope's `code`. */
    @POST("api/whatsapp/chat-search/cards/manual")
    suspend fun waManualCardCreate(@Body body: WaManualCardReq): WaManualJobResponse

    @GET("api/whatsapp/chat-search/cards/manual/jobs/{id}")
    suspend fun waManualCardJob(@Path("id") id: Long): WaManualJob

    /** Cancel a job: 204. */
    @DELETE("api/whatsapp/chat-search/cards/manual/jobs/{id}")
    suspend fun waManualCardCancel(@Path("id") id: Long): Response<Unit>

    /** Delete a manual card with its words and vectors: 204. */
    @DELETE("api/whatsapp/chat-search/cards/{id}")
    suspend fun waCardDelete(@Path("id") id: Long): Response<Unit>

    /** What a card edit may name (facets, detail kinds, the recall query range). */
    @GET("api/whatsapp/chat-search/cards/edit-options")
    suspend fun waCardEditOptions(): CiEditOptions

    /** Edit a card in place; 200 answers the card as the explore read does. 409 `stale` / `not_done`. */
    @PUT("api/whatsapp/chat-search/cards/{id}")
    suspend fun waCardEdit(@Path("id") id: Long, @Body body: CiCardEdit): CiCardFull

    @POST("api/whatsapp/chat-search/tags/query")
    suspend fun waChatSearchTags(@Body body: WaTagsReq): WaTagsResponse

    /** Tag type-ahead; a null [cat] or [q] is left out of the URL. */
    @GET("api/whatsapp/chat-search/tags")
    suspend fun waChatSearchTagSuggest(
        @Query("cat") cat: String?,
        @Query("q") q: String?,
        @Query("limit") limit: Int,
    ): WaTagSuggestResponse

    @POST("api/whatsapp/chat-search/pick")
    suspend fun waChatSearchPick(@Body body: WaPickReq): WaPickCounts

    // ── Chat index explorer + glossary (admin; 404 "chat search is off" while the feature is off) ──────
    @GET("api/whatsapp/chat-search/explore/overview")
    suspend fun ciOverview(): CiOverview

    @GET("api/whatsapp/chat-search/explore/families")
    suspend fun ciFamilies(@Query("offset") offset: Int, @Query("limit") limit: Int): CiFamiliesPage

    /** A chat's nodes of [level] (null = sessions), or the children of [parent]: exactly one of [family] and [parent]. */
    @GET("api/whatsapp/chat-search/explore/nodes")
    suspend fun ciNodes(
        @Query("family") family: Long?,
        @Query("parent") parent: Long?,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
    ): CiNodesPage

    @GET("api/whatsapp/chat-search/explore/nodes/{id}")
    suspend fun ciNode(@Path("id") id: Long): CiNodeDetail

    @GET("api/whatsapp/chat-search/explore/nodes/{id}/messages")
    suspend fun ciNodeMessages(@Path("id") id: Long, @Query("offset") offset: Int, @Query("limit") limit: Int): CiMessagesWire

    @GET("api/whatsapp/chat-search/explore/cards")
    suspend fun ciCards(@Query("family") family: Long, @Query("offset") offset: Int, @Query("limit") limit: Int): CiCardsPage

    @GET("api/whatsapp/chat-search/explore/cards/{id}")
    suspend fun ciCard(@Path("id") id: Long): CiCardFull

    @GET("api/whatsapp/chat-search/explore/storage")
    suspend fun ciStorage(): CiStorage

    @GET("api/whatsapp/chat-search/lexicon")
    suspend fun lexicon(): Lexicon

    @POST("api/whatsapp/chat-search/lexicon/entries")
    suspend fun lexiconAdd(@Body body: LexEntryReq): LexEntry

    @PUT("api/whatsapp/chat-search/lexicon/entries/{id}")
    suspend fun lexiconSave(@Path("id") id: Long, @Body body: LexEntryPutReq): LexEntry

    /** 204; a 409 `stale` means the entry changed since [version]. */
    @DELETE("api/whatsapp/chat-search/lexicon/entries/{id}")
    suspend fun lexiconDelete(@Path("id") id: Long, @Query("version") version: Long): Response<Unit>

    @POST("api/whatsapp/chat-search/lexicon/rejected")
    suspend fun lexiconReject(@Body body: LexTermReq): LexRejected

    /** A DELETE with a JSON body: the term to take back (204; 404 when it is not rejected). */
    @HTTP(method = "DELETE", path = "api/whatsapp/chat-search/lexicon/rejected", hasBody = true)
    suspend fun lexiconUnreject(@Body body: LexTermReq): Response<Unit>

    // Smart tags (admin; 404 "chat search is off" while off).
    @GET("api/whatsapp/chat-search/smart-tags")
    suspend fun smartTags(): SmartTagList

    @POST("api/whatsapp/chat-search/smart-tags")
    suspend fun smartTagAdd(@Body body: SmartTagReq): SmartTag

    /** A 409 `stale` means the tag changed since the body's version; `duplicate` that the name is taken. */
    @PUT("api/whatsapp/chat-search/smart-tags/{id}")
    suspend fun smartTagSave(@Path("id") id: Long, @Body body: SmartTagPutReq): SmartTag

    @DELETE("api/whatsapp/chat-search/smart-tags/{id}")
    suspend fun smartTagDelete(@Path("id") id: Long): Response<Unit>

    /** Answers the tag with its new counts. */
    @PUT("api/whatsapp/chat-search/smart-tags/{id}/labels")
    suspend fun smartTagLabel(@Path("id") id: Long, @Body body: SmartTagLabelReq): SmartTag

    @GET("api/whatsapp/chat-search/smart-tags/{id}/members")
    suspend fun smartTagMembers(@Path("id") id: Long, @Query("limit") limit: Int, @Query("offset") offset: Int): StPage

    @GET("api/whatsapp/chat-search/smart-tags/{id}/maybe")
    suspend fun smartTagMaybe(@Path("id") id: Long, @Query("limit") limit: Int, @Query("offset") offset: Int): StPage

    @GET("api/whatsapp/chat-search/smart-tags/{id}/candidates")
    suspend fun smartTagCandidates(@Path("id") id: Long, @Query("limit") limit: Int): StCandidates

    // Storylines (admin; 404 "chat search is off" while off).
    @GET("api/whatsapp/chat-search/storylines")
    suspend fun storylines(): StorylineList

    @GET("api/whatsapp/chat-search/storylines/{id}/episodes")
    suspend fun storylineEpisodes(@Path("id") id: Long, @Query("limit") limit: Int, @Query("offset") offset: Int): StorylineEpisodes

    /** Rename; 400 with the reason, 409 `stale`, 404 gone. */
    @PUT("api/whatsapp/chat-search/storylines/{id}")
    suspend fun storylineRename(@Path("id") id: Long, @Body body: StorylineRenameReq): Storyline

    /** Back to the automatic name; answers the storyline. */
    @DELETE("api/whatsapp/chat-search/storylines/{id}/name")
    suspend fun storylineResetName(@Path("id") id: Long, @Query("version") version: Long): Storyline

    /** 202: the build is queued or running. */
    @POST("api/whatsapp/chat-search/storylines/rebuild")
    suspend fun storylineRebuild(@Body body: StorylineRebuildReq): StorylineBuildReply

    // ── Jellyfin ─────────────────────────────────────────────────────────────────
    @GET("api/jellyfin/config")
    suspend fun jellyfinConfig(): JellyfinConfig

    @POST("api/jellyfin/config")
    suspend fun jellyfinSaveConfig(@Body body: JellyfinConfigPatch): JellyfinConfig

    @POST("api/jellyfin/test")
    suspend fun jellyfinTest(@Body body: JellyfinTestBody): JellyfinTestResponse

    @GET("api/jellyfin/streams")
    suspend fun jellyfinStreams(): JellyfinStreamsResponse

    @GET("api/watchdog/status")
    suspend fun watchdogStatus(): WatchdogStatus

    @GET("api/watchdog/events")
    suspend fun watchdogEvents(@Query("limit") limit: Int): WatchdogEventsResponse

    @POST("api/watchdog/targets/{id}/pause")
    suspend fun watchdogPause(@Path("id") id: String, @Body body: WatchdogPauseBody): WatchdogTarget

    @POST("api/watchdog/targets/{id}/resume")
    suspend fun watchdogResume(@Path("id") id: String): WatchdogTarget

    @GET("api/autofix")
    suspend fun autofixStatus(): AutoFixResponse

    @POST("api/autofix/start")
    suspend fun autofixStart(): AutoFixResponse

    @POST("api/autofix/reply")
    suspend fun autofixReply(@Body body: AutoFixReplyBody): AutoFixResponse

    @GET("api/droid/update")
    suspend fun droidUpdate(): DroidUpdateResponse

    /** [url] is the server's relative `apkPath`; Retrofit resolves it against the base URL. */
    @Streaming
    @GET
    suspend fun downloadDroidApk(@Url url: String): retrofit2.Response<okhttp3.ResponseBody>
}
