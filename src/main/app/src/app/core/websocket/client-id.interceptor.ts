/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpInterceptorFn } from "@angular/common/http";
import { inject } from "@angular/core";
import { CLIENT_ID_HEADER, TAB_ID } from "./tab-id";

export const clientIdInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isZacRequest(request.url)) return next(request);
  return next(
    request.clone({ setHeaders: { [CLIENT_ID_HEADER]: inject(TAB_ID) } }),
  );
};

const isZacRequest = (url: string) =>
  new URL(url, window.location.href).origin === window.location.origin;
