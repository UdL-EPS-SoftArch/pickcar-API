Feature: Payment status webhooks
  In order to know the final outcome of payments that the provider settles later
  As the PickCar platform
  I want Stripe webhook events to update the status of the matching payments

  # Events are posted to POST /webhooks/stripe without login, signed with the webhook secret like Stripe does

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B85000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "8585AAA" for company "B85000001" with status "ACTIVE"
    And There is a booking of vehicle "8585AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has a "CHARGE" payment of 20691 with transaction "pi_charge_1"

  Scenario: A succeeded PaymentIntent marks its pending charge as succeeded
    When Stripe sends the event "payment_intent.succeeded" for the object "pi_charge_1"
    Then The response code is 200
    And The webhook outcome is "UPDATED"
    And The payment with transaction "pi_charge_1" has status "SUCCEEDED"
    And There is an audit entry "STATUS_CHANGE" for entity type "Payment"

  Scenario: A failed PaymentIntent marks its pending charge as failed
    When Stripe sends the event "payment_intent.payment_failed" for the object "pi_charge_1"
    Then The response code is 200
    And The payment with transaction "pi_charge_1" has status "FAILED"

  Scenario: An authorized PaymentIntent marks its pending deposit hold as succeeded
    Given The booking of driver "driver@sample.app" has a "DEPOSIT_HOLD" payment of 30000 with transaction "pi_hold_1"
    When Stripe sends the event "payment_intent.amount_capturable_updated" for the object "pi_hold_1"
    Then The response code is 200
    And The payment with transaction "pi_hold_1" has status "SUCCEEDED"

  Scenario: A cancelled PaymentIntent marks the release of its deposit hold as succeeded
    Given The booking of driver "driver@sample.app" has a "DEPOSIT_HOLD" payment of 30000 with transaction "pi_hold_1"
    And The payment with transaction "pi_hold_1" was marked "SUCCEEDED"
    And The booking of driver "driver@sample.app" has a "DEPOSIT_RELEASE" payment of 30000 with transaction "pi_hold_1:canceled"
    When Stripe sends the event "payment_intent.canceled" for the object "pi_hold_1"
    Then The response code is 200
    And The payment with transaction "pi_hold_1:canceled" has status "SUCCEEDED"
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by "EMAIL, PUSH"
    And The payment with transaction "pi_hold_1" has status "SUCCEEDED"

  Scenario Outline: A refund settled by Stripe gets its final status
    Given The booking of driver "driver@sample.app" has a "REFUND" payment of 5000 with transaction "re_1"
    And The payment with transaction "re_1" was marked "<recorded>"
    When Stripe sends the event "<event>" for the object "re_1" with status "<stripeStatus>"
    Then The response code is 200
    And The payment with transaction "re_1" has status "<final>"

    Examples:
      | recorded  | event          | stripeStatus | final     |
      | PENDING   | refund.updated | succeeded    | SUCCEEDED |
      | SUCCEEDED | refund.failed  | failed       | FAILED    |
      | SUCCEEDED | refund.updated | canceled     | FAILED    |
      | SUCCEEDED | refund.updated | pending      | SUCCEEDED |

  Scenario: A repeated event leaves the payment as it is
    When Stripe sends the event "payment_intent.succeeded" for the object "pi_charge_1"
    And Stripe sends the event "payment_intent.succeeded" for the object "pi_charge_1"
    Then The response code is 200
    And The webhook outcome is "UNCHANGED"
    And The payment with transaction "pi_charge_1" has status "SUCCEEDED"

  Scenario: A late failure does not revert a succeeded charge
    Given The payment with transaction "pi_charge_1" was marked "SUCCEEDED"
    When Stripe sends the event "payment_intent.payment_failed" for the object "pi_charge_1"
    Then The response code is 200
    And The webhook outcome is "IGNORED"
    And The payment with transaction "pi_charge_1" has status "SUCCEEDED"

  Scenario Outline: Events for unknown payments or of other types are acknowledged and ignored
    When Stripe sends the event "<event>" for the object "<object>"
    Then The response code is 200
    And The webhook outcome is "IGNORED"
    And The payment with transaction "pi_charge_1" has status "PENDING"

    Examples:
      | event                    | object        |
      | payment_intent.succeeded | pi_unknown_1  |
      | customer.created         | pi_charge_1   |

  Scenario Outline: An event without a valid Stripe signature is rejected
    When Stripe sends the event "payment_intent.succeeded" for the object "pi_charge_1" <signature>
    Then The response code is 400
    And The error message is "<message>"
    And The payment with transaction "pi_charge_1" has status "PENDING"

    Examples:
      | signature                  | message                                  |
      | signed with another secret | The webhook signature is not valid       |
      | signed 10 minutes ago      | The webhook signature has expired        |
      | without a signature        | The webhook signature is missing         |

  Scenario: A signed event that is not valid JSON is rejected
    When Stripe sends a signed webhook with body "not json"
    Then The response code is 400
    And The error message is "The webhook payload is not a valid Stripe event"

  Scenario: Webhooks are rejected while no webhook secret is configured
    When I verify a Stripe webhook without a webhook secret
    Then The webhook verification fails with "pickcar.payments.stripe.webhook-secret is required to receive Stripe webhooks"
