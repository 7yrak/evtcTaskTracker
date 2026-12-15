import { Component, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { BRANDING } from '../../../core/branding';

@Component({
  selector: 'app-logo',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="logo-wrap" [class.logo-on-dark]="onDark()" [style.gap.px]="showText() ? 10 : 0">

      <!-- ── Badge mark ─────────────────────────────────────────────── -->
      @if (brand.logoUrl) {
        <img [src]="brand.logoUrl" [attr.alt]="brand.company" [style.height.px]="size()" style="display:block; width:auto;">
      } @else {
      <svg [attr.width]="size()" [attr.height]="size()"
           viewBox="0 0 48 48" xmlns="http://www.w3.org/2000/svg"
           style="flex-shrink:0; display:block;">
        <defs>
          <linearGradient [attr.id]="gradientId" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%"   stop-color="var(--accent-strong)"/>
            <stop offset="100%" stop-color="var(--accent)"/>
          </linearGradient>
        </defs>

        <!-- Rounded square badge -->
        <rect width="48" height="48" rx="12" [attr.fill]="'url(#' + gradientId + ')'"/>

        <!-- Shared crossbar (the top bar of both T's) -->
        <rect x="9" y="11" width="30" height="5" rx="2.5" fill="var(--on-accent)"/>

        <!-- Left T stem (blanco) -->
        <rect x="13" y="11" width="5" height="22" rx="2.5" fill="var(--on-accent)"/>

        <!-- Right T stem -->
        <rect x="30" y="11" width="5" height="22" rx="2.5" fill="var(--on-accent)"/>

        <!-- Milestone dot at base of right stem -->
        <circle cx="32.5" cy="37" r="4.5" fill="var(--accent-bright)"/>
        <circle cx="32.5" cy="37" r="2" fill="var(--on-accent)" opacity="0.6"/>
      </svg>
      }

      <!-- ── Logotype text ────────────────────────────────────────────── -->
      @if (showText()) {
        <div class="logo-text-wrap">
          <span class="logo-word-task">Task</span><span class="logo-word-tracker">Tracker</span>
          <span class="logo-company">{{ brand.company }}</span>
        </div>
      }
    </div>
  `,
  styles: [`
    .logo-wrap {
      display: flex;
      align-items: center;
      text-decoration: none;
      user-select: none;
    }

    .logo-text-wrap {
      font-family: var(--font-body);
      line-height: 1;
      letter-spacing: -0.4px;
    }

    .logo-company {
      display: block;
      margin-top: 3px;
      font-size: 0.42em;
      font-weight: 600;
      letter-spacing: 0.14em;
      text-transform: uppercase;
      color: var(--header-fg, var(--text-secondary, currentColor));
      opacity: 0.8;
    }

    .logo-on-dark .logo-company { color: var(--text-on-dark); }

    .logo-word-task {
      font-weight: 800;
      font-size: inherit;
      color: var(--header-fg-strong, var(--text-primary));
    }

    .logo-word-tracker {
      font-weight: 400;
      font-size: inherit;
      color: var(--header-label, var(--accent));
    }

    /* On dark backgrounds */
    .logo-on-dark .logo-word-task    { color: var(--text-on-dark); }
    .logo-on-dark .logo-word-tracker { color: var(--login-detail); }
  `]
})
export class LogoComponent {
  private static seq = 0;
  readonly gradientId = `tt-grad-${LogoComponent.seq++}`;
  readonly brand = BRANDING;
  size     = input<number>(36);
  showText = input<boolean>(true);
  onDark   = input<boolean>(false);
}
