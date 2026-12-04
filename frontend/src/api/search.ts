import client from '@/api/client'
import type { SearchResult } from '@/types/search'

export const searchApi = {
    async query(query: string, limit: number = 3): Promise<SearchResult> {
        const { data } = await client.post<SearchResult>('/search', {
            query,
            limit,
        })

        return data
    },
}

export default searchApi
