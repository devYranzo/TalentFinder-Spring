import { computed, ref, toValue, type MaybeRefOrGetter } from 'vue'
import { storeToRefs } from 'pinia'

import { getErrorMessage } from '@/api/errors'
import filemanagerService from '@/api/files'
import { searchApi } from '@/api/search'
import { useSearchStore } from '@/stores/search'
import type { SearchHit } from '@/types/search'

const MIN_QUERY_LENGTH = 3
const MAX_QUERY_LENGTH = 500

/** isReady: opcional (ref, getter o booleano). */
export function useSearch(isReady: MaybeRefOrGetter<boolean> = true) {
    const store = useSearchStore()
    const { query, lastQuery, results, discarded, searched, loading, error } = storeToRefs(store)

    // Id del documento que se está abriendo, para deshabilitar su botón mientras carga
    const openingId = ref<number | null>(null)

    const canSearch = computed(
        () => toValue(isReady) && !loading.value && query.value.trim().length >= MIN_QUERY_LENGTH,
    )

    async function buscar() {
        if (!canSearch.value) return

        const id = ++store.requestId
        const text = query.value.trim().slice(0, MAX_QUERY_LENGTH)

        loading.value = true
        error.value = ''

        try {
            const res = await searchApi.search(text)
            if (id !== store.requestId) return // reset() (p. ej. logout) mientras esperábamos
            results.value = res.results
            discarded.value = res.discarded
            lastQuery.value = text
            searched.value = true
        } catch (e) {
            if (id !== store.requestId) return
            results.value = []
            discarded.value = 0
            searched.value = false
            error.value = getErrorMessage(e)
        } finally {
            if (id === store.requestId) loading.value = false
        }
    }

    async function abrir(hit: SearchHit) {
        if (openingId.value !== null) return

        openingId.value = hit.documentId
        try {
            await filemanagerService.viewFile(hit.documentId, hit.filename)
        } catch (e) {
            error.value = getErrorMessage(e, 'No se pudo abrir el documento.')
        } finally {
            openingId.value = null
        }
    }

    return {
        query,
        lastQuery,
        results,
        discarded,
        searched,
        loading,
        error,
        openingId,
        canSearch,
        buscar,
        abrir,
        reset: store.reset,
    }
}