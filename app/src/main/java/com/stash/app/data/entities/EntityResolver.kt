package com.stash.app.data.entities

import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.EntityProvider
import com.stash.app.data.settings.ProviderKeysStore

/** Chooses the right official source for an entity's category and runs the lookup. */
class EntityResolver(private val providerKeys: ProviderKeysStore) {
    suspend fun lookup(entity: EntityEntity): LookupOutcome = when (entity.provider) {
        EntityProvider.ANILIST -> AniListClient.lookup(entity.rawName, entity.category)
        EntityProvider.TMDB -> TmdbClient.lookup(entity.rawName, entity.category, providerKeys.tmdbKey())
        EntityProvider.RAWG -> RawgClient.lookup(entity.rawName, providerKeys.rawgKey())
        EntityProvider.GITHUB -> GitHubClient.lookup(entity.rawName)
        else -> LookupOutcome.NotFound
    }

    suspend fun resolveCandidate(entity: EntityEntity, candidate: EntityCandidate): LookupOutcome =
        when (entity.provider) {
            EntityProvider.TMDB -> TmdbClient.resolveCandidate(entity.category, candidate, providerKeys.tmdbKey())
            EntityProvider.RAWG -> RawgClient.resolveCandidate(candidate, providerKeys.rawgKey())
            else -> LookupOutcome.Resolved(candidate.toDetails())
        }
}
