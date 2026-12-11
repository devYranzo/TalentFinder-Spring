import { ref } from 'vue'
import { defineStore } from 'pinia'

import type { SearchHit } from '@/types/search'

export const useSearchStore = defineStore('search', () => {
    // Lo que el usuario está escribiendo
    const query = ref('')
    // Lo que se buscó de verdad (no cambia mientras se escribe otra cosa)
    const lastQuery = ref('')
    const results = ref<SearchHit[]>([])
    const discarded = ref(0)
    // true cuando ya hay una respuesta del servidor (aunque venga vacía)
    const searched = ref(false)
    const loading = ref(false)
    const error = ref('')

    const requestId = ref(0)

    function reset() {
        requestId.value++
        query.value = ''
        lastQuery.value = ''
        results.value = []
        discarded.value = 0
        searched.value = false
        loading.value = false
        error.value = ''
    }

    return { query, lastQuery, results, discarded, searched, loading, error, requestId, reset }
})