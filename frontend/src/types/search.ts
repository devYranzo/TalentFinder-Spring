export interface SearchHit {
    documentId: number
    filename: string
    folderId: number | null
    page: number
    score: number
    snippet: string
}

export interface SearchResponse {
    results: SearchHit[]
    discarded: number
}