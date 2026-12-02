/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { TestBed } from "@angular/core/testing";
import { MutationObserver } from "@tanstack/angular-query-experimental";
import { of } from "rxjs";
import { fromPartial } from "../../../test-helpers";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { HttpParamsError } from "./http-client";
import { QUERY_CLIENT } from "./query-client";

describe("QUERY_CLIENT", () => {
  const foutAfhandelen = jest.fn().mockReturnValue(of());
  const error = new HttpErrorResponse({ status: 500 });

  beforeEach(() => {
    jest.clearAllMocks();
    TestBed.configureTestingModule({
      providers: [
        {
          provide: FoutAfhandelingService,
          useValue: fromPartial<FoutAfhandelingService>({
            foutAfhandelen,
          }),
        },
      ],
    });
  });

  it("reports a failed read through the error handling", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);

    await expect(
      queryClient.query({
        queryKey: ["fakeEndpoint"],
        queryFn: () => Promise.reject(error),
        retry: false,
      }),
    ).rejects.toBe(error);

    expect(foutAfhandelen).toHaveBeenCalledWith(error);
  });

  it("reports nothing for a read that has already reported its own failure", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);
    const alreadyReported = "De server heeft code 500 geretourneerd.";

    await expect(
      queryClient.query({
        queryKey: ["fakeEndpoint"],
        queryFn: () => Promise.reject(alreadyReported),
        retry: false,
      }),
    ).rejects.toBe(alreadyReported);

    expect(foutAfhandelen).not.toHaveBeenCalled();
  });

  it("reports a read that has given up once, not once per retry", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);

    await expect(
      queryClient.query({
        queryKey: ["fakeEndpoint"],
        queryFn: () => Promise.reject(error),
        retry: 2,
        retryDelay: 0,
      }),
    ).rejects.toBe(error);

    expect(foutAfhandelen).toHaveBeenCalledTimes(1);
  });

  it("reports nothing for a read that succeeds", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);

    await queryClient.query({
      queryKey: ["fakeEndpoint"],
      queryFn: () => Promise.resolve("fakeResponse"),
    });

    expect(foutAfhandelen).not.toHaveBeenCalled();
  });

  it("reports nothing for a missing path parameter, since that is a programming error the user cannot act on", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);
    const httpParamsError = new HttpParamsError("fakeMissingParameter");

    await expect(
      queryClient.query({
        queryKey: ["fakeEndpoint"],
        queryFn: () => Promise.reject(httpParamsError),
        retry: false,
      }),
    ).rejects.toBe(httpParamsError);

    expect(foutAfhandelen).not.toHaveBeenCalled();
    expect(console.error).not.toHaveBeenCalled();
  });

  it("reports nothing for a read that says it handles its own failure", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);

    await expect(
      queryClient.query({
        queryKey: ["fakeEndpoint"],
        queryFn: () => Promise.reject(error),
        retry: false,
        meta: { reportErrors: false },
      }),
    ).rejects.toBe(error);

    expect(foutAfhandelen).not.toHaveBeenCalled();
    expect(console.error).not.toHaveBeenCalled();
  });

  it("only logs a failed refetch to the console, so a background poll neither closes a dialog the user is in nor interrupts them", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);
    const queryKey = ["fakeEndpoint"];

    await queryClient.query({
      queryKey,
      queryFn: () => Promise.resolve("fakeResponse"),
    });
    await expect(
      queryClient.query({
        queryKey,
        queryFn: () => Promise.reject(error),
        retry: false,
      }),
    ).rejects.toBe(error);

    expect(foutAfhandelen).not.toHaveBeenCalled();
    expect(console.error).toHaveBeenCalledWith(error);
  });

  it("reports a failed refetch through the error handling when the read says the user is waiting on every refetch", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);
    const queryKey = ["fakeEndpoint"];
    const meta = { reportFailedRefetch: true };

    await queryClient.query({
      queryKey,
      queryFn: () => Promise.resolve("fakeResponse"),
      meta,
    });
    await expect(
      queryClient.query({
        queryKey,
        queryFn: () => Promise.reject(error),
        retry: false,
        meta,
      }),
    ).rejects.toBe(error);

    expect(foutAfhandelen).toHaveBeenCalledWith(error);
    expect(console.error).not.toHaveBeenCalled();
  });

  it("reports a refetch that fails because the session expired through the error handling, so the user is sent to log in", async () => {
    const queryClient = TestBed.inject(QUERY_CLIENT);
    const queryKey = ["fakeEndpoint"];
    const loggedOut = new HttpErrorResponse({
      status: 0,
      url: "https://example.com/rest/fakeEndpoint",
    });

    await queryClient.query({
      queryKey,
      queryFn: () => Promise.resolve("fakeResponse"),
    });
    await expect(
      queryClient.query({
        queryKey,
        queryFn: () => Promise.reject(loggedOut),
        retry: false,
      }),
    ).rejects.toBe(loggedOut);

    expect(foutAfhandelen).toHaveBeenCalledWith(loggedOut);
    expect(console.error).not.toHaveBeenCalled();
  });
});

describe("the mutation cache of QUERY_CLIENT", () => {
  const foutAfhandelen = jest.fn().mockReturnValue(of());
  const error = new HttpErrorResponse({ status: 400 });

  beforeEach(() => {
    jest.clearAllMocks();
    jest.spyOn(console, "error").mockImplementation(() => undefined);
    TestBed.configureTestingModule({
      providers: [
        {
          provide: FoutAfhandelingService,
          useValue: fromPartial<FoutAfhandelingService>({ foutAfhandelen }),
        },
      ],
    });
  });

  function mutate(
    options: ConstructorParameters<typeof MutationObserver>[1],
    variables?: unknown,
  ) {
    const queryClient = TestBed.inject(QUERY_CLIENT);
    return new MutationObserver(queryClient, options)
      .mutate(variables)
      .catch(() => undefined);
  }

  it("reports a write the server fails through the error handling", async () => {
    await mutate({
      mutationFn: () => Promise.reject(error),
      meta: { invalidate: undefined },
    });

    expect(foutAfhandelen).toHaveBeenCalledWith(error);
  });

  it("reports a failed write that was not built by ZacQueryClient as well, since the cache reports every write", async () => {
    await mutate({ mutationFn: () => Promise.reject(error) });

    expect(foutAfhandelen).toHaveBeenCalledWith(error);
  });

  it("reports nothing for a write that says it handles its own failure", async () => {
    await mutate({
      mutationFn: () => Promise.reject(error),
      meta: { invalidate: undefined, reportErrors: false },
    });

    expect(foutAfhandelen).not.toHaveBeenCalled();
  });

  it("only logs an error that is no response of the server, so a programming error shows no dialog the user cannot act on", async () => {
    const programmingError = new Error("fakeError");

    await mutate({
      mutationFn: () => Promise.reject(programmingError),
      meta: { invalidate: undefined },
    });

    expect(foutAfhandelen).not.toHaveBeenCalled();
    expect(console.error).toHaveBeenCalledWith(programmingError);
  });

  it("runs the effects of the service before the onSuccess of the mutation, and invalidates before the service settles", async () => {
    const steps: string[] = [];

    await mutate(
      {
        mutationFn: () => Promise.resolve("fakeResponse"),
        onSuccess: () => steps.push("component onSuccess"),
        meta: {
          onSuccess: () => steps.push("service onSuccess"),
          invalidate: () => steps.push("invalidate"),
          onSettled: () => steps.push("service onSettled"),
        },
      },
      "fakeVariables",
    );

    expect(steps).toEqual([
      "service onSuccess",
      "component onSuccess",
      "invalidate",
      "service onSettled",
    ]);
  });

  it("still invalidates and settles a write the server accepted as a success when the onSuccess of the component throws", async () => {
    const invalidate = jest.fn();
    const onSettled = jest.fn();

    await mutate(
      {
        mutationFn: () => Promise.resolve("fakeResponse"),
        onSuccess: () => {
          throw new Error("fakeError");
        },
        meta: { invalidate, onSettled },
      },
      "fakeVariables",
    );

    expect(invalidate).toHaveBeenCalledWith(
      expect.objectContaining({
        variables: "fakeVariables",
        response: "fakeResponse",
        error: null,
      }),
    );
    expect(onSettled).toHaveBeenCalledWith(
      "fakeResponse",
      null,
      "fakeVariables",
    );
    expect(foutAfhandelen).not.toHaveBeenCalled();
  });

  it("gives the invalidation the error of a failed write, so a rule that invalidates after a failure too can apply", async () => {
    const invalidate = jest.fn();

    await mutate(
      {
        mutationFn: () => Promise.reject(error),
        meta: { invalidate, reportErrors: false },
      },
      "fakeVariables",
    );

    expect(invalidate).toHaveBeenCalledWith(
      expect.objectContaining({ response: undefined, error }),
    );
  });
});
