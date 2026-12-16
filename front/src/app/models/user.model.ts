import { ProfileRef } from '../core/auth';

export interface AppUser {
  id: number;
  username: string;
  displayName: string;
  profile: ProfileRef;
  enabled: boolean;
  createdAt: string;
  lastLoginAt: string | null;
  /** Si quien consulta puede editar, cambiar la clave o borrar a este usuario (lo calcula el servidor). */
  manageable: boolean;
}

export interface CreateUserRequest { username: string; displayName: string; profileId: number; password: string; }
export interface UpdateUserRequest { displayName: string; profileId: number; enabled: boolean; }
