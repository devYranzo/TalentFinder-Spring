export interface IndexingStatus {
    pending: number
    indexing: number
    indexed: number
    failed: number
    embeddingModel: string
}