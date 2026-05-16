import type { UserDTO } from './auth'

export type LibraryAccessType = 'team' | 'group' | 'private'

export interface LibraryDTO {
  id: number
  libraryId: string
  name: string
  description: string | null
  teamGroupId: number | null
  accessType: LibraryAccessType
  createdBy: Pick<UserDTO, 'id'> & { name: string }
  createdAt: string
  updatedAt: string
}

export interface LibraryStatsDTO {
  assetCount: number
  totalSize: number
  folderCount: number
  lastUpdatedAt: string | null
}

export interface CreateLibraryPayload {
  name: string
  description?: string
  teamGroupId?: number | null
  accessType?: LibraryAccessType
}

export type UpdateLibraryPayload = Partial<CreateLibraryPayload>

export interface FolderDTO {
  id: number
  folderId: string
  libraryId: number
  parentId: number | null
  name: string
  path: string
  sortOrder: number
  createdAt: string
}

export interface FolderTreeNodeDTO {
  id: number
  folderId: string
  parentId: number | null
  name: string
  path: string
  sortOrder: number
  assetCount: number
}

export interface FolderTreeNode extends FolderTreeNodeDTO {
  children: FolderTreeNode[]
  depth: number
}

export interface CreateFolderPayload {
  libraryId: number
  parentId?: number | null
  name: string
}

export interface UpdateFolderPayload {
  name?: string
  parentId?: number | null
  sortOrder?: number
}
