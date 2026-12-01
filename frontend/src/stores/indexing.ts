import { ref } from 'vue'
import { defineStore } from 'pinia'

import type { IndexingStatus } from '@/types/indexing'

function emptyStatus(): IndexingStatus {
    return {
        pending: 0,
        indexing: 0,
        indexed: 0,
        failed: 0,
        embeddingModel: '',
    }
}

// Solo estado. La lógica y el sondeo viven en useMotorStatus().
export const useIndexingStore = defineStore('indexing', () => {
    const status = ref<IndexingStatus>(emptyStatus())
    const loadingIngest = ref(false)
    const error = ref('')

    // Invalida peticiones y sondeos en vuelo.
    const requestId = ref(0)

    function reset() {
        requestId.value++
        status.value = emptyStatus()
        loadingIngest.value = false
        error.value = ''
    }

    return {
        status,
        loadingIngest,
        error,
        requestId,
        reset,
    }
})