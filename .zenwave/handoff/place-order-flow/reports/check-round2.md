# Check round 2: place-order-flow (payments side)

checkout: .zenwave/work/check, afk/place-order-flow at 25a888c (read-only; compile run on a `git archive` copy in the scratchpad)
board: .zenwave/work/check/docs/tasks.md (baseline/place-order-flow-6, S0..S7)
mode: zenwave-tasks-from-code-and-models, check (steps 2 to 4). Full suite not run (S7 review ran it green at 638f0fe; later commits are board only).

## Verdict

**No gaps.** Every path of PlaceOrderFlow that crosses PaymentsProcessing is implemented and tested, including the
two voidPayment triggers of round 2 (FulfillmentFailed, OrderConfirmationRejected). Only the KNOWN items below remain.

## Step 2: the models hold

- Lint `--strict`: OK, exit 0, for payments-processing-api, orders-checkout-api, catalog-inventory-api,
  fulfillment-shipping-api, notifications-consumer-api `domain-model.zdl`. No `zdl.data-lineage` warnings.
- Staleness: `zenwave-scripts.zw` @import = pom `payments-processing-api.version` = 0.2.2. Packaged service-all 0.2.2
  vs working copy (payments-processing-api at 7adad32, clean): `domain-model.zdl`, `openapi.yml`, `asyncapi.yml`,
  `asyncapi-client.yml` differ only in the version stamp line (working 0.2.0 / 0.2.1, packaged 0.2.2: the release
  workflow stamps them). No content drift: no regeneration needed.
- ZFL/ZDL identities: 5 `@zdl(...)` paths resolve; 6 payments commands, 9 Payment* events, NoPaymentResult /
  PaymentStartedResult in the ZDL; `@compensates(authorizePayment|reserveStock|startOrderCheckout|scheduleFulfillment)`
  name commands. Round-2 triggers: `FulfillmentFailed` (fulfillment-shipping zdl 160-167: orderId, reason; topic
  fulfillment-shipping.fulfillment-failed.event.avro.v1) and `OrderConfirmationRejected` (orders-checkout zdl 206-214:
  orderId, reason ORDER_CANCELLED | STOCK_NOT_HELD; topic orders-checkout.order-confirmation-rejected.event.avro.v1)
  exist and match `voidPayment`'s `@asyncapi` lines (payments zdl 190-191).
- Approved inputs untouched: `git diff baseline/place-order-flow-6..HEAD` touches no `src/test/resources`,
  `zenwave-scripts.zw`, `pom.xml`, `*.zfl`, `*.zdl`, `*api*.yml`. `place-order-flow.zfl` has no diff since
  baseline/place-order-flow-5.

## Step 3: paths (payments side)

| Path | Slice | Code | Flow test |
|---|---|---|---|
| OrderCreated > authorizePayment[authorized] > ... > FulfillmentScheduled > capturePayment > PaymentCaptured > end completed | S1 | done | PlaceOrderFlowCompletedIntegrationTest |
| ReservationExpired > expireReservation > call getPaymentStatus[NoPayment / PaymentStarted] | S2 | done | PlaceOrderFlowReservationTimerIntegrationTest |
| authorizePayment[declined] > PaymentDeclined > ... > end orderCancelled | S3 | done | PlaceOrderFlowCancelledIntegrationTest#declined |
| authorizePayment[failed] > retryPayment[retried] > reauthorizePayment ... > retryPayment[retry-exhausted] > end orderCancelled | S4 | done | PlaceOrderFlowRetryIntegrationTest, #retriesExhausted |
| FulfillmentScheduled > capturePayment[PaymentCaptureFailed] > voidPayment[voided / void-failed] > end orderCancelled | S5 | done | #captureFailed, #voidFailed |
| FulfillmentFailed > voidPayment[voided / void-failed] > end orderCancelled | S6 | done (T-27) | #fulfillmentFailed (T-28, with redelivery) |
| PaymentAuthorized (late) > confirmOrder[stock-not-held / order-cancelled] > OrderConfirmationRejected > voidPayment > end orderCancelled | S7 | done (T-27) | PlaceOrderFlowLateAuthorizationIntegrationTest#stockNotHeld, #orderCancelled (T-30) |
| StartOrderCheckout > StockUnavailable > end stockGone; notificationFailed | - | no payments step | - |

## Step 4: commands against the model (focus: voidPayment, zfl 237-252, zdl 185-194)

- voidPayment (PaymentsProcessingServiceImpl:242-270): one method for the 3 triggers. Guard: no Payment, or status not
  AUTHORIZED / CAPTURE_FAILED -> no-op, no event (zdl 188, `@transition(from: [AUTHORIZED, CAPTURE_FAILED])` zdl 193;
  zfl 242 "no-op when there is nothing to void"). Processor void; VOIDED + voidedAt + PaymentVoided, or VOID_FAILED +
  voidFailedAt + PaymentVoidFailed (zdl 194, zfl 248-251); failureReason keeps VoidPaymentInput.reason (ADR 0002, A-03).
- FulfillmentFailedConsumerService / OrderConfirmationRejectedConsumerService (T-27): implement the generated
  `IFulfillmentFailedEventV1ConsumerService` / `IOrderConfirmationRejectedEventV1ConsumerService`; MapStruct maps
  orderId, reason to VoidPaymentInput (zdl 141-144); no unmapped-target warning. Topics in application.yml equal the
  producers' AsyncAPI addresses.
- Tests: FulfillmentFailedConsumerServiceTest (C-02 AUTHORIZED -> VOIDED, result shape C-04; redelivery; C-04 VOIDED
  no-op), OrderConfirmationRejectedConsumerServiceTest (C-05 STOCK_NOT_HELD, C-06 ORDER_CANCELLED; redelivery);
  flow tests T-28, T-30 assert exactly PaymentAuthorized + PaymentVoided per orderId and the reason carried.
  void-failed for these triggers is the same trigger-independent method, covered by voidPaymentTest (T-24) and
  #voidFailed (T-26).
- Other commands unchanged since round 1 (no production code in the range except the two adapters, mappers and
  application.yml): authorizePayment, reauthorizePayment, retryPayment, capturePayment, getPaymentStatus as in
  reports/check.md.
- Listeners: all 7 generated `I*ConsumerService` interfaces have one implementation (OrderCreated, FulfillmentScheduled,
  FulfillmentFailed, OrderConfirmationRejected, own PaymentFailed, PaymentRetried, PaymentCaptureFailed).
- Project checks: `mvn -DskipTests clean test-compile` BUILD SUCCESS. Unmapped-target warnings only on the generated
  PaymentsProcessingServiceMapper (as round 1, not runtime-breaking). No `TODO` / `UnsupportedOperationException` in
  src/main.

## KNOWN (out of scope, not gaps)

- Transactional outbox (next loop, decided by the person): voidPayment sends inside its transaction, the others after
  commit; a failed send is never re-sent.
- Steps of the other bounded contexts (confirmOrder, confirmStockReservation, releaseStock incl. the RELEASED no-op of
  the late authorization, expireReservation, cancelOrder, scheduleFulfillment, cancelFulfillment, notifications) are
  their own repositories' boards.

## Notes (no action for the flow)

- `check-board.sh docs/tasks.md`: board OK, 33 tasks in 8 slices; warnings only that fix tasks T-32, T-33 have no
  `model:` lines.
- Tags: arcadia-editions-architecture has no `baseline/place-order-flow-6` tag (latest -5; the ZFL is unchanged since);
  payments-processing-api has no local `release/service-all/v0.2.2` tag (latest local v0.2.1; content checked against
  the 0.2.2 jar instead). The board header names both. Untracked `business-flows/place-order-flow.experimental.zfl` in
  the architecture clone: not the approved flow, ignored.
