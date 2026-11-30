package com.raavivi.sysmon.core.model

import kotlinx.serialization.Serializable

// Wire shapes of the storylines (`/api/whatsapp/chat-search/storylines*`, admin). A storyline groups the
// conversations about one subject that recur over weeks; the server builds them and names them (the owner may
// rename one). Names and every result's text are the owner's private text: nothing here is ever logged.

/**
 * One storyline. [nameSource] is "auto" (its words), "model" (the local model wrote it on an asked build) or "owner";
 * [version] is what a rename sends back; the times are unix seconds.
 */
@Serializable
data class Storyline(
    val id: Long = 0,
    val name: String = "",
    val nameSource: String = "auto",
    val version: Long = 1,
    val episodes: Int = 0,
    val chats: Int = 0,
    val firstTs: Long = 0,
    val lastTs: Long = 0,
)

/** What a finished build made: only [shown] (the storylines on the list) is read. */
@Serializable
data class StorylineCounts(val shown: Int = 0)

/**
 * The state of the storyline build. [state] is "idle", "running" or "queued"; [builtAt] is the unix seconds the
 * last build finished (null before the first); [named] is how many storylines the last build gave a model name;
 * [naming] is what the last asked build named by ("model" or "terms", null before one); [error] is a kind string of
 * the last failure, else null ([MODEL_UNAVAILABLE] with a good build: only the naming failed).
 */
@Serializable
data class StorylineBuild(
    val state: String = "idle",
    val builtAt: Double? = null,
    val full: Boolean = false,
    val counts: StorylineCounts? = null,
    val named: Int = 0,
    val naming: String? = null,
    val error: String? = null,
)

/** The build's error kind when the naming model could not start: the build itself worked, with term names. */
const val MODEL_UNAVAILABLE = "model_unavailable"

/** `GET .../storylines`, newest last episode first. */
@Serializable
data class StorylineList(
    val storylines: List<Storyline> = emptyList(),
    val build: StorylineBuild = StorylineBuild(),
)

/** `GET .../storylines/{id}/episodes`: the conversations of one storyline in time order, shaped like search results. */
@Serializable
data class StorylineEpisodes(
    val total: Int = 0,
    val results: List<WaConvResult> = emptyList(),
)

/** `PUT .../storylines/{id}`: the [version] the client read and the new name. */
@Serializable
data class StorylineRenameReq(val version: Long, val name: String)

/** `POST .../storylines/rebuild`: [full] groups every storyline again from the start. */
@Serializable
data class StorylineRebuildReq(val full: Boolean)

/** `202` answer of the rebuild route. */
@Serializable
data class StorylineBuildReply(val build: StorylineBuild = StorylineBuild())
