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
import { UtilService } from "../../core/service/util.service";
import { ScreenEvent } from "../../core/websocket/model/screen-event";
import { ScreenEventId } from "../../core/websocket/model/screen-event-id";
import { WebsocketListener } from "../../core/websocket/model/websocket-listener";
import { WebsocketService } from "../../core/websocket/websocket.service";
import { BatchProcessService } from "./batch-process.service";

describe(BatchProcessService.name, () => {
  let service: BatchProcessService;
  let websocketService: WebsocketService;
  let utilService: UtilService;
  let translateService: TranslateService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        WebsocketService,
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

    websocketService = TestBed.inject(WebsocketService);
    jest.spyOn(websocketService, "removeListener").mockReturnValue();
    jest
      .spyOn(websocketService, "addListener")
      .mockReturnValue(
        new WebsocketListener(
          new ScreenEvent("ANY", "ANY", new ScreenEventId("1")),
          jest.fn(),
        ),
      );

    utilService = TestBed.inject(UtilService);
    jest.spyOn(utilService, "closeProgressDialog").mockReturnValue();
    jest
      .spyOn(utilService, "openProgressDialog")
      .mockReturnValue(new Observable());

    translateService = TestBed.inject(TranslateService);
    jest.spyOn(translateService, "instant").mockReturnValue("mock-translation");
  });

  describe(BatchProcessService.prototype.subscribe.name, () => {
    test("should set websocket subscriptions", () => {
      service.subscribe({
        ids: ["1", "2"],
        progressSubscription: {
          opcode: "ANY",
          objectType: "ANY",
          onNotification: jest.fn(),
        },
        finally: jest.fn(),
      });

      expect(websocketService.addListener).toHaveBeenCalledTimes(2);
      expect(websocketService.addListener).toHaveBeenCalledWith(
        "ANY",
        "ANY",
        "1",
        expect.any(Function),
      );
      expect(websocketService.addListener).toHaveBeenCalledWith(
        "ANY",
        "ANY",
        "2",
        expect.any(Function),
      );
    });
  });

  describe("final subscription", () => {
    const finalEvent = new ScreenEvent("UPDATED", "ZAKEN_VERDELEN", {
      resource: "resource-id",
      detail: "2",
    });

    const subscribeWithFinalSubscription = (
      onFinalNotification?: (event: ScreenEvent) => void,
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
      const finalListenerCall = jest
        .mocked(websocketService.addListener)
        .mock.calls.find(([, , objectId]) => objectId === "resource-id");
      const triggerFinalEvent = () => finalListenerCall?.[3](finalEvent);
      return { finallyCallback, callOrder, triggerFinalEvent };
    };

    test("passes the final event to its callback before calling finally", () => {
      const onFinalNotification = jest.fn();
      const { callOrder, triggerFinalEvent } =
        subscribeWithFinalSubscription(onFinalNotification);

      triggerFinalEvent();

      expect(onFinalNotification).toHaveBeenCalledWith(finalEvent);
      expect(callOrder).toEqual(["onNotification", "finally"]);
    });

    test("calls only finally on the final event when no callback is given", () => {
      const { finallyCallback, triggerFinalEvent } =
        subscribeWithFinalSubscription();

      triggerFinalEvent();

      expect(finallyCallback).toHaveBeenCalledTimes(1);
    });

    test("still calls finally and passes the error on when the callback throws, so the batch never waits for the timeout", () => {
      const callbackError = new Error("callback failed");
      const { finallyCallback, triggerFinalEvent } =
        subscribeWithFinalSubscription(() => {
          throw callbackError;
        });

      expect(triggerFinalEvent).toThrow(callbackError);
      expect(finallyCallback).toHaveBeenCalledTimes(1);
    });
  });

  describe(BatchProcessService.prototype.stop.name, () => {
    test("should close the process dialog", () => {
      service.stop();

      expect(utilService.closeProgressDialog).toHaveBeenCalledTimes(1);
    });

    test("remove all subscriptions", () => {
      service.subscribe({
        ids: ["1", "2"],
        progressSubscription: {
          opcode: "ANY",
          objectType: "ANY",
          onNotification: jest.fn(),
        },
        finally: jest.fn(),
      });

      service.stop();

      expect(websocketService.removeListener).toHaveBeenCalledTimes(2);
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
