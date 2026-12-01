
import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { storeToRefs } from 'pinia'

import { getErrorMessage } from '@/api/errors'
import { searchApi } from '@/api/search'
import { useSearchStore } from '@/stores/search'

const MIN_QUERY_LENGTH = 3
const MAX_QUERY_LENGTH = 500

let copiadoTimer: ReturnType<typeof setTimeout> | undefined

function formatScore(score: number): string {
    return new Intl.NumberFormat('es-ES', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
    }).format(score * 100)
}

export function useSearch(isReady: MaybeRefOrGetter<boolean> = true) {
    const store = useSearchStore()

    const {
        query,
        results,
        loading,
        error,
        copiado,
        hasSearched,
    } = storeToRefs(store)

    const canSearch = computed(
        () =>
            toValue(isReady) &&
            !loading.value &&
            query.value.trim().length >= MIN_QUERY_LENGTH,
    )

    async function buscar() {
        if (!canSearch.value) return

        const id = ++store.requestId

        loading.value = true
        results.value = []
        error.value = ''
        copiado.value = false
        hasSearched.value = false

        try {
            const response = await searchApi.query(
                query.value.trim().slice(0, MAX_QUERY_LENGTH),
            )

            if (id !== store.requestId) return

            results.value = response.results ?? []
            hasSearched.value = true
        } catch (e) {
            if (id !== store.requestId) return

            error.value = getErrorMessage(e)
        } finally {
            if (id === store.requestId) {
                loading.value = false
            }
        }
    }

    async function copiarAlPortapapeles() {
        if (!results.value.length) return

        const texto = results.value
            .map((result, index) => {
                return [
                    `${index + 1}. ${result.filename}`,
                    `Documento: ${result.documentId}`,
                    `Carpeta: ${result.folderId}`,
                    `Página: ${result.page}`,
                    `Similitud: ${formatScore(result.score)}%`,
                    '',
                    result.snippet,
                ].join('\n')
            })
            .join('\n\n--------------------------------\n\n')

        try {
            await navigator.clipboard.writeText(texto)

            copiado.value = true

            clearTimeout(copiadoTimer)

            copiadoTimer = setTimeout(() => {
                copiado.value = false
            }, 2000)
        } catch (e) {
            console.error('Error al copiar:', e)
        }
    }

    return {
        query,
        results,
        loading,
        error,
        copiado,
        hasSearched,
        canSearch,
        buscar,
        copiarAlPortapapeles,
        reset: store.reset,
    }
}
