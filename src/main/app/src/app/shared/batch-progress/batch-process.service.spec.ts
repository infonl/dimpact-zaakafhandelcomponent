/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import { provideHttpClientTesting } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { TranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { Observable, of } from "rxjs";
import { testQueryClient } from "../../../../setupJest";
import { ScreenEventStreamService } from "../../core/screen-events/screen-event-stream.service";
import { UtilService } from "../../core/service/util.service";
import { GeneratedType } from "../utils/generated-types";
import { BatchProcessService } from "./batch-process.service";

describe(BatchProcessService.name, () => {
  let service: BatchProcessService;
  let screenEventStreamService: ScreenEventStreamService;
  let utilService: UtilService;
  let translateService: TranslateService;

  const receive = (
    objectType: GeneratedType<"ScreenEventType">,
    resource: string,
    detail: string | null = null,
  ) =>
    screenEventStreamService.messages$.next({
      opcode: "UPDATED",
      objectType,
      objectId: { resource, detail },
      timestamp: 0,
    });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        ScreenEventStreamService,
        UtilService,
        {
          provide: TranslateService,
          useValue: {
            instant: jest.fn((message: string) => message),
            get: jest.fn().mockReturnValue(of("")), // Mocking the get method to return an observable
          },
        },
      ],
    });

    service = TestBed.inject(BatchProcessService);

    screenEventStreamService = TestBed.inject(ScreenEventStreamService);

    utilService = TestBed.inject(UtilService);
    jest.spyOn(utilService, "closeProgressDialog").mockReturnValue();
    jest
      .spyOn(utilService, "openProgressDialog")
      .mockReturnValue(new Observable());

    translateService = TestBed.inject(TranslateService);
    jest.spyOn(translateService, "instant").mockReturnValue("mock-translation");
  });

  describe(BatchProcessService.prototype.subscribe.name, () => {
    test("counts an event for each id of the batch once", () => {
      const onNotification = jest.fn();
      service.subscribe({
        ids: ["1", "2"],
        progressSubscription: {
          opcode: "ANY",
          objectType: "ZAKEN_VERDELEN",
          onNotification,
        },
        finally: jest.fn(),
      });

      receive("ZAKEN_VERDELEN", "1");
      receive("ZAKEN_VERDELEN", "1");
      receive("ZAAK", "2");

      expect(onNotification).toHaveBeenCalledTimes(1);
      expect(onNotification).toHaveBeenCalledWith(
        "1",
        expect.objectContaining({ objectType: "ZAKEN_VERDELEN" }),
      );
    });
  });

  describe("final subscription", () => {
    const finalEvent: GeneratedType<"ScreenEvent"> = {
      opcode: "UPDATED",
      objectType: "ZAKEN_VERDELEN",
      objectId: { resource: "resource-id", detail: "2" },
      timestamp: 0,
    };

    const subscribeWithFinalSubscription = (
      onFinalNotification?: (event: GeneratedType<"ScreenEvent">) => void,
    ) => {
      const finallyCallback = jest.fn();
      const callOrder: string[] = [];
      finallyCallback.mockImplementation(() => callOrder.push("finally"));
      service.subscribe({
        ids: ["1"],
        progressSubscription: { opcode: "ANY", objectType: "ZAKEN_VERDELEN" },
        finalSubscription: {
          opcode: "UPDATED",
          objectType: "ZAKEN_VERDELEN",
          screenEventResourceId: "resource-id",
          onNotification: onFinalNotification
            ? (event) => {
                callOrder.push("onNotification");
                onFinalNotification(event);
              }
            : undefined,
        },
        finally: finallyCallback,
      });
      const triggerFinalEvent = () =>
        receive("ZAKEN_VERDELEN", "resource-id", "2");
      return { finallyCallback, callOrder, triggerFinalEvent };
    };

    test("passes the final event to its callback before calling finally", () => {
      const onFinalNotification = jest.fn();
      const { callOrder, triggerFinalEvent } =
        subscribeWithFinalSubscription(onFinalNotification);

      triggerFinalEvent();

      expect(onFinalNotification).toHaveBeenCalledWith(
        expect.objectContaining({
          objectType: finalEvent.objectType,
          objectId: finalEvent.objectId,
        }),
      );
      expect(callOrder).toEqual(["onNotification", "finally"]);
    });

    test("ends the batch on the final event of any type when the final subscription is for ANY type", () => {
      const finallyCallback = jest.fn();
      service.subscribe({
        ids: ["taak-1"],
        progressSubscription: { opcode: "ANY", objectType: "TAAK" },
        finalSubscription: {
          opcode: "UPDATED",
          objectType: "ANY",
          screenEventResourceId: "resource-id",
        },
        finally: finallyCallback,
      });

      receive("TAKEN_VERDELEN", "resource-id");

      expect(finallyCallback).toHaveBeenCalledTimes(1);
    });

    test("calls only finally on the final event when no callback is given", () => {
      const { finallyCallback, triggerFinalEvent } =
        subscribeWithFinalSubscription();

      triggerFinalEvent();

      expect(finallyCallback).toHaveBeenCalledTimes(1);
    });

    test("still calls finally and reports the error when the callback throws, so the batch never waits for the timeout", () => {
      const callbackError = new Error("callback failed");
      const consoleError = jest.spyOn(console, "error").mockImplementation();
      const { finallyCallback, triggerFinalEvent } =
        subscribeWithFinalSubscription(() => {
          throw callbackError;
        });

      triggerFinalEvent();

      expect(consoleError).toHaveBeenCalledWith(
        "Batch final event callback failed",
        callbackError,
      );
      expect(finallyCallback).toHaveBeenCalledTimes(1);
      consoleError.mockRestore();
    });
  });

  describe(BatchProcessService.prototype.stop.name, () => {
    test("should close the process dialog", () => {
      service.stop();

      expect(utilService.closeProgressDialog).toHaveBeenCalledTimes(1);
    });

    test("stops following the events of the batch", () => {
      const onNotification = jest.fn();
      service.subscribe({
        ids: ["1", "2"],
        progressSubscription: {
          opcode: "ANY",
          objectType: "ZAKEN_VERDELEN",
          onNotification,
        },
        finally: jest.fn(),
      });

      service.stop();
      receive("ZAKEN_VERDELEN", "1");

      expect(onNotification).not.toHaveBeenCalled();
    });
  });

  describe(BatchProcessService.prototype.showProgress.name, () => {
    test("should open the process dialog", () => {
      service.showProgress("message");

      expect(utilService.openProgressDialog).toHaveBeenCalledTimes(1);
    });

    test("should set a timeout when a timeout is passed", () => {
      const setTimeout = jest.spyOn(window, "setTimeout");

      service.showProgress("message", {
        onTimeout: jest.fn(),
      });

      expect(setTimeout).toHaveBeenCalledTimes(1);
    });

    test("should default to a 5 minute timeout when no duration is passed", () => {
      jest.useFakeTimers();
      const onTimeout = jest.fn();
      service.showProgress("message", { onTimeout });

      jest.advanceTimersByTime(5 * 60 * 1000 - 1);
      expect(onTimeout).not.toHaveBeenCalled();

      jest.advanceTimersByTime(1);
      expect(onTimeout).toHaveBeenCalledTimes(1);
    });

    test("should call the timeout callback after the timeout", () => {
      jest.useFakeTimers();
      const timeout = 100;
      const onTimeout = jest.fn();
      service.showProgress("message", {
        onTimeout: onTimeout,
        durationInMs: timeout,
      });

      jest.advanceTimersByTime(timeout + 1);
      expect(onTimeout).toHaveBeenCalledTimes(1);
    });

    test("after the timeout it should call to stop the progress", async () => {
      const stop = jest.spyOn(service, "stop");
      jest.useFakeTimers();
      const timeout = 100;
      const onTimeout = jest.fn();
      service.showProgress("message", {
        onTimeout: onTimeout,
        durationInMs: timeout,
      });

      jest.advanceTimersByTime(timeout + 1);
      await jest.runAllTimersAsync(); // To call the `.finally()` of the promise
      expect(stop).toHaveBeenCalledTimes(1);
    });
  });
});
