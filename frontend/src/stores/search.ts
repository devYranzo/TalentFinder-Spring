
import { ref } from 'vue'
import { defineStore } from 'pinia'
import type { SearchDocument } from '@/types/search'

export const useSearchStore = defineStore('search', () => {
    const query = ref('')
    const limit = ref(3)

    const results = ref<SearchDocument[]>([])
    const loading = ref(false)
    const error = ref('')
    const copiado = ref(false)
    const hasSearched = ref(false)

    const requestId = ref(0)

    function reset() {
        requestId.value++

        query.value = ''
        limit.value = 3

        results.value = []
        loading.value = false
        error.value = ''
        copiado.value = false
        hasSearched.value = false
    }

    return {
        query,
        limit,
        results,
        loading,
        error,
        copiado,
        hasSearched,
        requestId,
        reset,
    }
})
