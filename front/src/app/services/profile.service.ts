import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PermissionCatalog, Profile, ProfileRequest } from '../models/profile.model';
import { API_BASE_URL } from '../config/api.config';

@Injectable({ providedIn: 'root' })
export class ProfileService {
  private http = inject(HttpClient);
  private base = `${API_BASE_URL}/profiles`;

  getAll(): Observable<Profile[]> { return this.http.get<Profile[]>(this.base); }
  catalog(): Observable<PermissionCatalog> { return this.http.get<PermissionCatalog>(`${this.base}/catalog`); }
  create(req: ProfileRequest): Observable<Profile> { return this.http.post<Profile>(this.base, req); }
  update(id: number, req: ProfileRequest): Observable<Profile> { return this.http.put<Profile>(`${this.base}/${id}`, req); }
  delete(id: number): Observable<void> { return this.http.delete<void>(`${this.base}/${id}`); }
}
