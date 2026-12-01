/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpClient,
  provideHttpClient,
  withInterceptors,
  withXhr,
} from "@angular/common/http";
import {
  ApplicationConfig,
  inject,
  Injector,
  isDevMode,
  LOCALE_ID,
  provideAppInitializer,
  provideEnvironmentInitializer,
  provideZoneChangeDetection,
} from "@angular/core";
import { MAT_DATE_LOCALE } from "@angular/material/core";
import {
  MAT_DIALOG_DEFAULT_OPTIONS,
  MatDialogConfig,
} from "@angular/material/dialog";
import { MatIconRegistry } from "@angular/material/icon";
import { MatPaginatorIntl } from "@angular/material/paginator";
import { MAT_SNACK_BAR_DEFAULT_OPTIONS } from "@angular/material/snack-bar";
import { provideAnimationsAsync } from "@angular/platform-browser/animations/async";
import {
  NavigationError,
  provideRouter,
  Router,
  RouteReuseStrategy,
  TitleStrategy,
} from "@angular/router";
import {
  provideTranslateService,
  TranslateLoader,
  TranslateService,
} from "@ngx-translate/core";
import {
  provideTanStackQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { withDevtools } from "@tanstack/angular-query-experimental/devtools";
import { createAsyncStoragePersister } from "@tanstack/query-async-storage-persister";
import { persistQueryClient } from "@tanstack/query-persist-client-core";
import { APP_ROUTES } from "./app.routes";
import { ZacTitleStrategy } from "./core/breadcrumbs/zac-title-strategy";
import { clientIdInterceptor } from "./core/screen-events/client-id.interceptor";
import { ScreenEventSync } from "./core/screen-events/screen-event-sync";
import { provideStartupPrefetch } from "./core/startup-prefetch";
import { createCacheBustingTranslateLoader } from "./core/translate-loader.service";
import { provideZacDateAdapter } from "./date-time";
import { RouteReuseStrategyService } from "./informatie-objecten/route-reuse-strategy.service";
import { QUERY_CLIENT } from "./shared/http/query-client";
import {
  PERSISTED_READS_VERSION,
  shouldDehydrateQuery,
} from "./shared/http/should-dehydrate-query";
import { paginatorLanguageInitializerFactory } from "./shared/paginator/paginator-language-initializer";
import { PaginatorTranslator } from "./shared/paginator/paginator-translator";

export const appConfig: ApplicationConfig = {
  providers: [
    // Keeps zone.js when v21 defaults zoneless
    provideZoneChangeDetection(),
    provideAnimationsAsync(),
    provideHttpClient(withXhr(), withInterceptors([clientIdInterceptor])),
    provideRouter(APP_ROUTES),
    { provide: TitleStrategy, useClass: ZacTitleStrategy },
    provideEnvironmentInitializer(() => inject(ScreenEventSync)),
    // When a resolver fails on the first page load, Angular resets the address bar to the
    // root url. Keep the url the user asked for, so a reload retries it. This listens to the
    // public router events because they fire after that reset; withNavigationErrorHandler
    // runs before it, so its url change would be overwritten.
    provideEnvironmentInitializer(() => {
      const router = inject(Router);
      router.events.subscribe((event) => {
        if (event instanceof NavigationError && !router.navigated)
          window.history.replaceState(null, "", event.url);
      });
    }),
    provideTranslateService({
      fallbackLang: "nl",
      loader: {
        provide: TranslateLoader,
        useFactory: createCacheBustingTranslateLoader,
        deps: [HttpClient],
      },
    }),
    { provide: RouteReuseStrategy, useClass: RouteReuseStrategyService },
    { provide: LOCALE_ID, useValue: "nl-NL" },
    { provide: MAT_DATE_LOCALE, useValue: "nl-NL" },
    provideZacDateAdapter(),
    {
      provide: MAT_DIALOG_DEFAULT_OPTIONS,
      useValue: {
        ...new MatDialogConfig(),
        width: "650px",
        autoFocus: "dialog",
      },
    },
    {
      provide: MAT_SNACK_BAR_DEFAULT_OPTIONS,
      useValue: { verticalPosition: "top" },
    },
    {
      provide: MatPaginatorIntl,
      useFactory: () =>
        new PaginatorTranslator(
          inject(TranslateService),
        ).getTranslatedPaginator(),
    },
    provideAppInitializer(() => {
      const initializerFn = paginatorLanguageInitializerFactory(
        inject(TranslateService),
        inject(Injector),
      );
      return initializerFn();
    }),
    provideTanStackQuery(
      QUERY_CLIENT,
      withDevtools(() => ({
        loadDevtools: isDevMode(),
        buttonPosition: "bottom-left",
      })),
    ),
    provideStartupPrefetch(),
    provideEnvironmentInitializer(() => {
      inject(MatIconRegistry).setDefaultFontSetClass(
        "material-symbols-outlined",
      );

      const queryClient = inject(QueryClient);
      // https://tanstack.com/query/latest/docs/framework/angular/devtools
      // @ts-expect-error -- window object extension
      window.__TANSTACK_QUERY_CLIENT__ = queryClient;

      persistQueryClient({
        queryClient,
        persister: createAsyncStoragePersister({
          storage: window.sessionStorage,
          key: "zac:tanstack:query",
        }),
        buster: PERSISTED_READS_VERSION,
        dehydrateOptions: { shouldDehydrateQuery },
      });
    }),
  ],
};
