# Assumptions and decisions

- **Amounts.** EUR uses `BigDecimal` with two decimals and `HALF_UP`. The base
  premium is insured value × rate per thousand / 1,000. The risk factor is
  applied when it applies and the 150.00 EUR minimum is respected.
  Intermediate results are not rounded. Proration uses the currency's
  decimals.
- **Rules.** In [EXERCISE_EUR v1](../src/backend/src/main/resources/application.yml)
  the insured range is 10,000 to 2,000,000 EUR. The loading (factor 1.10) and
  the review are separate rules, both with a strict 500,000 EUR threshold.
  Changing a rule requires a new market version (Markets page). A quote keeps
  the configuration it was priced with.
- **Time.** The platform clock uses UTC. A quote uses instants and is valid from
  creation until just before `expiredAt`, for 30 days at most. A policy uses
  inclusive calendar dates. The end is `start.plusYears(1).minusDays(1)`.
- **Proration.** Let D be the actual days of the term and R the days from the
  effective date to the end, both ends included. An endorsement records
  (new annual premium − previous) × R / D. A cancellation records
  −(annual premium × R / D). A withdrawal is only allowed before the effective
  date and offsets the original movement. See
  [ProrationService](../src/backend/src/main/java/com/northgate/insurance/policy/internal/domain/services/ProrationService.java).
- **History.** A policy can change status. An endorsement adds a version and
  keeps the previous ones. Only one endorsement can be pending (future
  effective date) at a time, so each endorsement is calculated on the version
  in force. The pending one can be withdrawn before its effective date and stays
  in the history as withdrawn. Financial adjustments are recorded as new
  movements. In the main backend the
  [projections](../src/backend/docs/adr/0003-cqrs-projection-persistence.md)
  may take a moment to show a committed command; the simple backend shows it at
  once.
- **Retries.** The quote and policy commands require an `Idempotency-Key`
  (UUID v4). It is reused to retry the same operation with the same content.
  The main backend scopes it by actor, operation and key, compares the SHA-256
  fingerprint of the canonical JSON and checks permissions again before
  replaying the HTTP status, body and `Location`. Default retention is 24 hours,
  per [ADR 0002](../src/backend/docs/adr/0002-http-idempotency.md). The simple
  backend accepts the header but does not store it.
- **Errors.** The client reads the HTTP status and the stable code in the
  [Problem Details](contrato-fe-be.md#errors). The correlation id lets you trace
  the failure.
