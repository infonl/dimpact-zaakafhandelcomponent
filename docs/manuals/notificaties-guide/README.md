# Notifications guide

ZAC receives notifications from Open Notificaties on `POST /rest/notificaties`. This guide tells a beheerder how ZAC
handles them, how to find a notification that failed, and how to have it handled again.

## How ZAC handles a notification

1. ZAC checks the `Authorization` header and the body, stores the notification in its database and answers `204`.
   Open Notificaties then considers the notification delivered.
2. A worker in ZAC handles the stored notification within a few seconds. Each kind of ZAC data that the notification
   changes has its own handler, for example the search index, the signaleringen or the productaanvragen.
3. When a handler fails, the worker tries only that handler again later. A Java `Error` in a handler, such as a
   `NoClassDefFoundError`, counts as a failed attempt too. The wait doubles from 30 seconds to at most
   1 hour per attempt.
4. When a failed handler reached the maximum number of its attempts (10 by default, about 3 hours in total), the
   notification **failed for good**. ZAC logs this and keeps the notification, so that a beheerder can have it handled
   again.

Some results of a handler are not a failure:

- When the resource of a handler no longer exists (Open Zaak answers `404`), for example because a document was
  deleted before ZAC handled its notification, the handler skips it. ZAC logs a warning, and the handler counts as
  succeeded, because a retry cannot help.
- When another handling of the same productaanvraag still holds its claim, the productaanvraag handler fails and the
  worker tries it again later. So a handling that a restart of ZAC interrupted is picked up once the claim is stale
  (after 10 minutes by default). ZAC creates at most one zaak per productaanvraag.

ZAC refuses with `400` a notification that it can never store or handle, so that Open Notificaties does not deliver
it again for a failure that cannot pass:

- a URL of more than 1000 characters, or a CloudEvent with an `id` or `source` of more than 1000 bytes in UTF-8;
- a NUL character (`\u0000`) or an unpaired UTF-16 surrogate in a field or a kenmerk;
- an `aanmaakdatum` or CloudEvent `time` outside the years 1 to 9999;
- a JSON body that is nested more than 1000 levels deep;
- a resource URL or `hoofdObject` whose last path segment is not a UUID, when a handler of ZAC applies to the
  notification. The ZGW APIs and the Objects API always end such a URL in a UUID.

When the search index handler cannot update the search index, because Solr, Open Zaak or Flowable does not answer, it
fails and the worker tries it again, as any other handler. The documenten of a zaak that ZAC reindexes after a change
of the zaakspecifieke autorisatie are an exception: ZAC reindexes them in the background, and retries a failure there
in the background too, for about an hour and not after a restart of ZAC. Such a failure does not make the
notification fail.

ZAC recognises a notification that Open Notificaties delivers again, and does not handle it twice. When ZAC receives
the same change as a classic notification and as a CloudEvent, it handles it once.

ZAC keeps a handled notification for 2 days after its receipt. It keeps a notification that failed for good for 14
days after its last attempt by default.

## Find a notification that failed for good

ZAC logs a `SEVERE` log event `Received notification failed for good`. It has these fields:

| Field | Meaning |
|---|---|
| `receivedNotificationId` | The id of the notification, for the admin endpoints below |
| `channel`, `resource`, `action` | The kanaal, resource and actie of the notification |
| `resourceUrl` | The resource that changed |
| `attempts` | The number of attempts |
| `failedHandlers` | The handlers that failed, such as `indexing` |

Find the cause in the log events of the same unit of work (`NOTIFICATION`) before you have the notification handled
again. For example, a handler fails while Solr or Open Zaak is not available.

## Have a failed notification handled again

The admin endpoints are under `/rest/admin/notificaties`. Only a user with the role `beheerder` can call them. They
need the access token of that user from Keycloak:

```bash
ZAC_URL=https://zac.example.com
TOKEN=$(curl --silent \
  --data client_id=zaakafhandelcomponent \
  --data-urlencode client_secret="$ZAC_CLIENT_SECRET" \
  --data grant_type=password \
  --data-urlencode username="$BEHEERDER_USERNAME" \
  --data-urlencode password="$BEHEERDER_PASSWORD" \
  https://keycloak.example.com/realms/zaakafhandelcomponent/protocol/openid-connect/token | jq -r .access_token)
```

Use the client and realm of your environment. When the ZAC client does not allow the password grant, get a token
in another way that your Keycloak allows.

### List the failed notifications

```bash
curl --header "Authorization: Bearer $TOKEN" "$ZAC_URL/rest/admin/notificaties/mislukt?page=0&rows=25"
```

The answer lists the newest failures first, with the failed handlers and their attempts:

```json
{
  "totaal": 1,
  "resultaten": [
    {
      "id": 4711,
      "vorm": "KLASSIEK",
      "kanaal": "ZAKEN",
      "resource": "ZAAK",
      "actie": "UPDATE",
      "hoofdObject": "https://openzaak.example.com/zaken/api/v1/zaken/0d9a5ef4-…",
      "resourceUrl": "https://openzaak.example.com/zaken/api/v1/zaken/0d9a5ef4-…",
      "aanmaakdatum": "2026-12-12T10:00:00.123456Z",
      "ontvangenOp": "2026-12-12T10:00:00.400Z",
      "laatstePoging": "2026-12-12T14:31:12.000Z",
      "pogingen": 10,
      "mislukteHandlers": [
        { "naam": "indexing", "status": "MISLUKT", "pogingen": 10, "laatsteFout": "…SolrServerException" }
      ],
      "isLeesbaar": true
    }
  ],
  "foutmelding": ""
}
```

A notification with `"isLeesbaar": false` holds a value that this version of ZAC cannot read, for example the code of
a handler that a later release of ZAC removed. The list shows its values as stored, and in `mislukteHandlers` every
handler of it with its code and status as stored, so a handler code that ZAC does not know shows why it cannot be read.
ZAC cannot handle it again, and removes it after the retention period like any other notification that failed for good.

### Have one notification handled again

```bash
curl --request POST --header "Authorization: Bearer $TOKEN" \
  "$ZAC_URL/rest/admin/notificaties/4711/opnieuw-verwerken"
```

| Answer | Meaning |
|---|---|
| `204` | ZAC handles the notification again, with a fresh number of attempts for it and for its failed handlers. Only the handlers that failed run again. |
| `404` | ZAC has no notification with this id, for example because it was removed after the retention period. |
| `409` | The notification did not fail for good: ZAC handled it already or will handle it. Or it cannot be read (`"isLeesbaar": false`), so handling it again would fail at once. |

### Have all failed notifications handled again

```bash
curl --request POST --header "Authorization: Bearer $TOKEN" \
  "$ZAC_URL/rest/admin/notificaties/mislukt/opnieuw-verwerken"
```

The answer gives the number of notifications that ZAC handles again, for example `{"aantal": 3}`. A notification that
cannot be read is counted too, and fails for good again at once. Its retention still counts from its first failure, so
handling all notifications again does not keep it longer.

## A notification that never reached ZAC

When ZAC was not reachable for longer than Open Notificaties retries (about 24 hours), ZAC has no record of the
notification. Offer it again in the admin of Open Notificaties: select the notification under _Notificaties_ and run
the action _Re-send the selected notifications to all subscriptions_, or for a CloudEvent select it under
_Cloud events_ and run _Re-send the selected cloudevents to all subscriptions_. ZAC recognises a notification that it
received before, so a resend is safe for ZAC. Open Notificaties sends it again to every abonnement that matches it,
not only to ZAC: check with the owners of the other abonnementen that they can receive it twice.

## Configuration

| Environment variable | Helm value | Default | Meaning |
|---|---|---|---|
| `NOTIFICATION_PROCESSING_MAX_ATTEMPTS` | `notifications.processing.maxAttempts` | `10` | Attempts of a handler before its notification failed for good |
| `NOTIFICATION_FAILED_RETENTION_DAYS` | `notifications.processing.failedRetentionDays` | `14` | Days after its last attempt that ZAC keeps a notification that failed for good, at least 2 |

## Switching to CloudEvents

ZAC accepts NL GOV CloudEvents next to classic notifications. Before you change the abonnement of ZAC in Open
Notificaties to `send_cloudevents`:

1. Set `NOTIFICATIONS_SOURCE` on Open Zaak and on Objecten, for example to
   `urn:nld:oin:<OIN of the organisation>:systeem:openzaak`. Open Notificaties refuses to publish a notification
   without a source when a CloudEvents abonnement matches it.
2. Check that ZAC uses the same base URL for the ZGW APIs (`ZGW_API_CLIENT_MP_REST_URL`) and for the Objects API
   (`objectenApi.url`) as Open Zaak and Objecten: a CloudEvent names the resource only by its UUID, and ZAC derives
   the URL from these settings.

During the switch, ZAC may receive a change as a classic notification and as a CloudEvent. It handles it once.
