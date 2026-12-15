import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AppUser, CreateUserRequest, UpdateUserRequest } from '../models/user.model';
import { API_BASE_URL } from '../config/api.config';

@Injectable({ providedIn: 'root' })
export class UserService {
  private http = inject(HttpClient);
  private base = `${API_BASE_URL}/users`;

  getAll(): Observable<AppUser[]> { return this.http.get<AppUser[]>(this.base); }
  create(req: CreateUserRequest): Observable<AppUser> { return this.http.post<AppUser>(this.base, req); }
  update(id: number, req: UpdateUserRequest): Observable<AppUser> { return this.http.put<AppUser>(`${this.base}/${id}`, req); }
  resetPassword(id: number, newPassword: string): Observable<void> {
    return this.http.post<void>(`${this.base}/${id}/password`, { newPassword });
  }
  delete(id: number): Observable<void> { return this.http.delete<void>(`${this.base}/${id}`); }
}
