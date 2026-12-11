import client from '@/api/client'
import type { SearchResponse } from '@/types/search'

export const searchApi = {
    async search(query: string, limit?: number): Promise<SearchResponse> {
        const { data } = await client.post<SearchResponse>('/search', { query, limit })
        return data
    },
}