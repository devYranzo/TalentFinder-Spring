import client from '@/api/client'
import type { SearchResult } from '@/types/search'

export const searchApi = {
    async query(query: string): Promise<SearchResult> {
        const { data } = await client.post<SearchResult>('/search', {
            query,
        })

        return data
    },
}

export default searchApi
