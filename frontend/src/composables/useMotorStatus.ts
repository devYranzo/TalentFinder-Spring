import { computed, getCurrentScope, onScopeDispose } from 'vue'
import { storeToRefs } from 'pinia'

import { getErrorMessage } from '@/api/errors'
import { indexingApi } from '@/api/indexing'
import { useIndexingStore } from '@/stores/indexing'

const POLL_MS = 2500

// Un único sondeo para toda la aplicación.
let timer: ReturnType<typeof setTimeout> | undefined
let polling = false
let pollSession = -1
let consumers = 0

function clearTimer() {
    clearTimeout(timer)
    timer = undefined
    polling = false
}

export function useMotorStatus() {
    const store = useIndexingStore()
    const { status, loadingIngest, error } = storeToRefs(store)

    // Hay búsquedas disponibles siempre que exista al menos un CV indexado.
    const isReady = computed(() => status.value.indexed > 0)

    async function fetchStatus() {
        const id = store.requestId

        try {
            const data = await indexingApi.getStatus()

            if (id !== store.requestId) return null

            status.value = data
            error.value = ''

            return data
        } catch (e) {
            if (id === store.requestId) {
                error.value = getErrorMessage(e)
            }

            return null
        }
    }

    function startPolling() {
        const id = store.requestId

        if (polling && pollSession === id) return

        clearTimer()

        polling = true
        pollSession = id

        const tick = async () => {
            if (id !== store.requestId) {
                clearTimer()
                return
            }

            const data = await fetchStatus()

            if (id !== store.requestId) {
                clearTimer()
                return
            }

            if (!data) {
                loadingIngest.value = false
                clearTimer()
                return
            }

            // Mientras existan documentos pendientes o en proceso,
            // seguimos actualizando el estado.
            if (data.pending > 0 || data.indexing > 0) {
                timer = setTimeout(tick, POLL_MS)
                return
            }

            // La indexación ha terminado.
            loadingIngest.value = false
            clearTimer()
        }

        timer = setTimeout(tick, POLL_MS)
    }

    /**
     * Carga el estado al entrar en la vista.
     * Si hay una indexación activa, inicia el sondeo.
     */
    async function init() {
        const data = await fetchStatus()

        if (!data) return

        if (data.pending > 0 || data.indexing > 0) {
            loadingIngest.value = true
            startPolling()
        } else {
            loadingIngest.value = false
        }
    }

    /**
     * Ejecuta una acción de indexación y espera a que termine.
     */
    async function lanzar(action: () => Promise<void>) {
        if (loadingIngest.value || status.value.indexing > 0) return

        const id = store.requestId

        loadingIngest.value = true
        error.value = ''

        try {
            await action()

            if (id !== store.requestId) return

            // El backend puede tardar un instante en reflejar
            // los documentos pendientes o en proceso.
            startPolling()
        } catch (e) {
            if (id !== store.requestId) return

            error.value = getErrorMessage(e)
            loadingIngest.value = false
        }
    }

    // Mantiene los nombres anteriores para no romper componentes
    // que todavía utilicen estas funciones.
    const encenderMotor = () => lanzar(indexingApi.reindexAll)
    const reindexar = () => lanzar(indexingApi.reindexAll)

    if (getCurrentScope()) {
        consumers++

        onScopeDispose(() => {
            consumers = Math.max(0, consumers - 1)

            if (consumers === 0) {
                clearTimer()
            }
        })
    }

    return {
        motorStatus: status,
        loadingIngest,
        error,
        isReady,
        init,
        encenderMotor,
        reindexar,
        fetchStatus,
    }
}