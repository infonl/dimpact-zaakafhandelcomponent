/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import {
  type CreateMutationOptions,
  type MutationKey,
  mutationOptions,
  queryOptions,
} from "@tanstack/angular-query-experimental";
import type { PathsWithMethod } from "openapi-typescript-helpers";
import { filter, finalize, lastValueFrom, map, Observable, tap } from "rxjs";
import { UtilService } from "../../core/service/util.service";
import type {
  ArgsTuple,
  Body,
  DeleteBody,
  Methods,
  PatchBody,
  PathParameters,
  Paths,
  PostBody,
  PutBody,
  UploadProgress,
} from "./http-client";
import { HttpClient, Response } from "./http-client";
import {
  applyRule,
  type Rule,
  type WriteEndpoint,
  type WriteMethod,
  type WriteRequest,
} from "./invalidation";
import { INVALIDATION_MAP } from "./invalidation-map";
import type { ZacMutationMeta } from "./query-client";

// From https://tanstack.com/query/latest/docs/framework/angular/guides/query-retries
const DEFAULT_RETRY_COUNT = 3;

const UPLOAD_PROGRESS_DESCRIPTION = "msg.document.uploaden.voortgang";

/** Retries only what could still succeed: a dropped connection or a server fault. */
const retryOnServerError = (failureCount: number, error: HttpErrorResponse) => {
  if (failureCount >= DEFAULT_RETRY_COUNT) return false;
  return error.status === 0 || error.status >= 500;
};

export enum StaleTimes {
  Infinite = Infinity,
  Long = 5 * 60 * 1000,
  Medium = 60 * 1000,
  Short = 15 * 1000,
  Instant = 0,
}

type WriteRequestOf<
  Path extends PathsWithMethod<Paths, Method>,
  Method extends WriteMethod,
> = { parameters?: PathParameters<Path, Method>; body?: Body<Path, Method> };

type MutationOptionsOf<
  Path extends PathsWithMethod<Paths, Method>,
  Method extends WriteMethod,
  Variables,
> = CreateMutationOptions<
  Response<Path, Method>,
  HttpErrorResponse,
  Variables,
  void
> & { mutationKey: MutationKey };

@Injectable({
  providedIn: "root",
})
export class ZacQueryClient {
  private readonly httpClient = inject(HttpClient);
  private readonly utilService = inject(UtilService);

  /**
   * The rule of `INVALIDATION_MAP` for a write, for the mutation cache to apply
   * once the write is done.
   */
  private invalidation<
    Path extends PathsWithMethod<Paths, Method>,
    Method extends WriteMethod,
    Variables,
  >(
    method: Method,
    path: Path,
    toRequest: (variables: Variables) => Partial<WriteRequest<Path, Method>>,
  ): ZacMutationMeta {
    // the compiler cannot follow the verb and the path through the key of the map
    const rule = INVALIDATION_MAP[
      `${method.toUpperCase()} ${path as string}` as WriteEndpoint
    ] as unknown as Rule<Path, Method>;
    // an endpoint without parameters or a body has none to give
    const toFullRequest = (variables: unknown) =>
      toRequest(variables as Variables) as WriteRequest<Path, Method>;

    return {
      invalidate: ({ client, variables, response, error }) => {
        if (rule.afterFailureToo)
          return applyRule(client, rule, toFullRequest(variables));
        if (error) return;
        return applyRule(client, rule, {
          ...toFullRequest(variables),
          response: response as Response<Path, Method>,
        });
      },
    };
  }

  /**
   * Adds what a service does after the write to its options: a snackbar,
   * caching the response, leaving the page. The mutation cache runs these, so a
   * component that gives `injectMutation` its own `onSuccess` keeps them.
   */
  public withEffects<
    TData,
    TError,
    TVariables,
    TOnMutateResult,
    TOptions extends CreateMutationOptions<
      TData,
      TError,
      TVariables,
      TOnMutateResult
    >,
  >(
    options: TOptions &
      CreateMutationOptions<TData, TError, TVariables, TOnMutateResult>,
    effects: {
      onSuccess?: (response: TData, variables: TVariables) => unknown;
      onSettled?: (
        response: TData | undefined,
        error: TError | null,
        variables: TVariables,
      ) => unknown;
    },
  ): TOptions {
    const { onSuccess, onSettled } = options.meta ?? {};
    return {
      ...options,
      meta: {
        ...options.meta,
        invalidate: options.meta?.invalidate,
        onSuccess: async (response: unknown, variables: unknown) => {
          await onSuccess?.(response, variables);
          await effects.onSuccess?.(response as TData, variables as TVariables);
        },
        onSettled: async (
          response: unknown,
          error: unknown,
          variables: unknown,
        ) => {
          await onSettled?.(response, error, variables);
          await effects.onSettled?.(
            response as TData | undefined,
            error as TError | null,
            variables as TVariables,
          );
        },
      },
    };
  }

  public GET<
    Path extends PathsWithMethod<Paths, Method>,
    Method extends Methods = "get",
  >(url: Path, ...args: ArgsTuple<PathParameters<Path, Method>>) {
    return queryOptions<Response<Path, Method>, HttpErrorResponse>({
      queryKey: [url, ...args],
      queryFn: () =>
        lastValueFrom(this.httpClient.GET<Path, Method>(url, ...args)),
      retry: retryOnServerError,
      refetchOnWindowFocus: false,
      staleTime: StaleTimes.Long,
      gcTime: StaleTimes.Long * 2,
    });
  }

  /**
   * `POST` that shows how much of the request body has been sent on the global progress
   * indicator. Uploading a document of hundreds of megabytes otherwise leaves the user staring
   * at a spinner for minutes.
   */
  public POST_WITH_PROGRESS<Path extends PathsWithMethod<Paths, "post">>(
    url: Path,
    ...args: ArgsTuple<PathParameters<Path, "post">>
  ) {
    return this.mutationWithProgress<Path, "post">("post", url, args, (body) =>
      this.httpClient.POST_WITH_PROGRESS<Path, "post">(url, body, ...args),
    );
  }

  public PUT_WITH_PROGRESS<Path extends PathsWithMethod<Paths, "put">>(
    url: Path,
    ...args: ArgsTuple<PathParameters<Path, "put">>
  ) {
    return this.mutationWithProgress<Path, "put">("put", url, args, (body) =>
      this.httpClient.PUT_WITH_PROGRESS<Path, "put">(url, body, ...args),
    );
  }

  private mutationWithProgress<
    Path extends PathsWithMethod<Paths, Method>,
    Method extends WriteMethod,
  >(
    method: Method,
    url: Path,
    args: ArgsTuple<PathParameters<Path, Method>>,
    request: (
      body: Body<Path, Method>,
    ) => Observable<UploadProgress<Response<Path, Method>>>,
  ) {
    const reportProgress = (percentage: number) =>
      this.utilService.setProgress({
        percentage,
        description: UPLOAD_PROGRESS_DESCRIPTION,
      });

    return mutationOptions<
      Response<Path, Method>,
      HttpErrorResponse,
      Body<Path, Method>,
      void
    >({
      mutationKey: [url, ...args],
      mutationFn: (body: Body<Path, Method>) => {
        reportProgress(0);
        return lastValueFrom(
          request(body).pipe(
            tap((progress) => {
              if (progress.state === "uploading")
                reportProgress(progress.percentage);
            }),
            filter((progress) => progress.state === "done"),
            map(
              (progress) => (progress as { body: Response<Path, Method> }).body,
            ),
            finalize(() => this.utilService.setProgress(null)),
          ),
        );
      },
      meta: this.invalidation<Path, Method, Body<Path, Method>>(
        method,
        url,
        (body) => ({ parameters: args.at(0), body }),
      ),
    });
  }

  /**
   * With `toRequest`, the variables are whatever the caller mutates with, as for
   * {@link DELETE}, so one mutation serves every item the user can act on.
   * Without it, the path parameters are fixed and the variables are the body.
   */
  public POST<Path extends PathsWithMethod<Paths, "post">, Variables>(
    url: Path,
    toRequest: (variables: Variables) => WriteRequestOf<Path, "post">,
  ): MutationOptionsOf<Path, "post", Variables>;
  public POST<Path extends PathsWithMethod<Paths, "post">>(
    url: Path,
    ...args: ArgsTuple<PathParameters<Path, "post">>
  ): MutationOptionsOf<Path, "post", PostBody<Path, "post">>;
  public POST<Path extends PathsWithMethod<Paths, "post">>(
    url: Path,
    ...args: unknown[]
  ) {
    const toRequest =
      typeof args[0] === "function"
        ? (args[0] as (variables: unknown) => WriteRequestOf<Path, "post">)
        : (body: unknown) => ({
            parameters: args[0] as PathParameters<Path, "post">,
            body: body as PostBody<Path, "post">,
          });

    return mutationOptions<
      Response<Path, "post">,
      HttpErrorResponse,
      unknown,
      void
    >({
      mutationKey: typeof args[0] === "function" ? [url] : [url, ...args],
      mutationFn: (variables) => {
        const { parameters, body } = toRequest(variables);
        return lastValueFrom(
          this.httpClient.POST<Path, "post">(
            url,
            body as PostBody<Path, "post">,
            ...([parameters] as ArgsTuple<PathParameters<Path, "post">>),
          ),
        );
      },
      meta: this.invalidation<Path, "post", unknown>("post", url, toRequest),
    });
  }

  /**
   * With `toRequest`, the variables are whatever the caller mutates with, as for
   * {@link DELETE}, so one mutation serves every item the user can act on.
   * Without it, the path parameters are fixed and the variables are the body.
   */
  public PUT<Path extends PathsWithMethod<Paths, "put">, Variables>(
    url: Path,
    toRequest: (variables: Variables) => WriteRequestOf<Path, "put">,
  ): MutationOptionsOf<Path, "put", Variables>;
  public PUT<Path extends PathsWithMethod<Paths, "put">>(
    url: Path,
    ...args: ArgsTuple<PathParameters<Path, "put">>
  ): MutationOptionsOf<Path, "put", PutBody<Path, "put">>;
  public PUT<Path extends PathsWithMethod<Paths, "put">>(
    url: Path,
    ...args: unknown[]
  ) {
    const toRequest =
      typeof args[0] === "function"
        ? (args[0] as (variables: unknown) => WriteRequestOf<Path, "put">)
        : (body: unknown) => ({
            parameters: args[0] as PathParameters<Path, "put">,
            body: body as PutBody<Path, "put">,
          });

    return mutationOptions<
      Response<Path, "put">,
      HttpErrorResponse,
      unknown,
      void
    >({
      mutationKey: typeof args[0] === "function" ? [url] : [url, ...args],
      mutationFn: (variables) => {
        const { parameters, body } = toRequest(variables);
        return lastValueFrom(
          this.httpClient.PUT<Path, "put">(
            url,
            body as PutBody<Path, "put">,
            ...([parameters] as ArgsTuple<PathParameters<Path, "put">>),
          ),
        );
      },
      meta: this.invalidation<Path, "put", unknown>("put", url, toRequest),
    });
  }

  /**
   * A search endpoint takes its filters in a request body, so it reads over `PUT`.
   * The body is part of the query key, which is what makes one set of filters
   * cacheable and invalidatable apart from the next.
   */
  public PUT_QUERY<
    Path extends PathsWithMethod<Paths, Method>,
    Method extends Methods = "put",
  >(
    url: Path,
    body: PutBody<Path, Method>,
    ...args: ArgsTuple<PathParameters<Path, Method>>
  ) {
    return queryOptions<Response<Path, Method>, HttpErrorResponse>({
      queryKey: [url, body, ...args],
      queryFn: () =>
        lastValueFrom(this.httpClient.PUT<Path, Method>(url, body, ...args)),
      retry: retryOnServerError,
      refetchOnWindowFocus: false,
      staleTime: StaleTimes.Short,
      gcTime: StaleTimes.Short * 2,
    });
  }

  /**
   * The variables are whatever the caller mutates with — the row of a table, an
   * id, a form value — and `toRequest` derives the path parameters and the body
   * from them. That keeps one set of options usable for every item the user can
   * click, rather than one per item, and gives every callback the item it acted
   * on. Endpoints without path parameters can leave it out: the variables are
   * then the request body.
   */
  public DELETE<
    Path extends PathsWithMethod<Paths, "delete">,
    // an endpoint without a request body has no variables of its own, so it is
    // mutated without an argument rather than with an explicit `undefined`
    Variables = [DeleteBody<Path, "delete">] extends [undefined]
      ? void
      : DeleteBody<Path, "delete">,
  >(
    url: Path,
    toRequest: (variables: Variables) => {
      parameters?: PathParameters<Path, "delete">;
      body?: DeleteBody<Path, "delete">;
    } = (variables) => ({ body: variables as DeleteBody<Path, "delete"> }),
  ) {
    return mutationOptions<
      Response<Path, "delete">,
      HttpErrorResponse,
      Variables,
      void
    >({
      mutationKey: [url],
      mutationFn: (variables: Variables) => {
        const { parameters, body } = toRequest(variables);

        return lastValueFrom(
          this.httpClient.DELETE<Path, "delete">(
            url,
            parameters as PathParameters<Path, "delete">,
            body,
          ),
        );
      },
      meta: this.invalidation<Path, "delete", Variables>(
        "delete",
        url,
        toRequest,
      ),
    });
  }

  /**
   * With `toRequest`, the variables are whatever the caller mutates with, as for
   * {@link DELETE}, so one mutation serves every item the user can act on.
   * Without it, the path parameters are fixed and the variables are the body.
   */
  public PATCH<Path extends PathsWithMethod<Paths, "patch">, Variables>(
    url: Path,
    toRequest: (variables: Variables) => WriteRequestOf<Path, "patch">,
  ): MutationOptionsOf<Path, "patch", Variables>;
  public PATCH<Path extends PathsWithMethod<Paths, "patch">>(
    url: Path,
    ...args: ArgsTuple<PathParameters<Path, "patch">>
  ): MutationOptionsOf<Path, "patch", PatchBody<Path, "patch">>;
  public PATCH<Path extends PathsWithMethod<Paths, "patch">>(
    url: Path,
    ...args: unknown[]
  ) {
    const toRequest =
      typeof args[0] === "function"
        ? (args[0] as (variables: unknown) => WriteRequestOf<Path, "patch">)
        : (body: unknown) => ({
            parameters: args[0] as PathParameters<Path, "patch">,
            body: body as PatchBody<Path, "patch">,
          });

    return mutationOptions<
      Response<Path, "patch">,
      HttpErrorResponse,
      unknown,
      void
    >({
      mutationKey: typeof args[0] === "function" ? [url] : [url, ...args],
      mutationFn: (variables) => {
        const { parameters, body } = toRequest(variables);
        return lastValueFrom(
          this.httpClient.PATCH<Path, "patch">(
            url,
            body as PatchBody<Path, "patch">,
            ...([parameters] as ArgsTuple<PathParameters<Path, "patch">>),
          ),
        );
      },
      meta: this.invalidation<Path, "patch", unknown>("patch", url, toRequest),
    });
  }
}
