export interface SearchDocument {
    documentId: number
    filename: string
    folderId: number
    page: number
    score: number
    snippet: string
}

export interface SearchResult {
    results: SearchDocument[]
}
