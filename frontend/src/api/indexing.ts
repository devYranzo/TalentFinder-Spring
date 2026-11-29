import api from '@/api/client'

export interface IndexingStatus {
    pending: number
    indexing: number
    indexed: number
    failed: number
    embeddingModel: string
}

export const indexingApi = {
    async getStatus(): Promise<IndexingStatus> {
        const { data } = await api.get<IndexingStatus>('/indexing/status')
        return data
    },

    async reindexAll(): Promise<void> {
        await api.post('/indexing/reindex-all')
    },
}

export default indexingApi
