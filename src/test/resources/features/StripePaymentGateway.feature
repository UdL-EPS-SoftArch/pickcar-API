Feature: Stripe payment gateway
  In order to move real money for bookings
  As the PickCar platform
  I want charges, deposit holds, captures, releases and refunds to be sent to Stripe

  # Stripe is replaced by a mock HTTP server that checks each request and returns a canned response

  Scenario: A charge creates a confirmed PaymentIntent at Stripe
    Given Stripe answers "POST /v1/payment_intents" with status 200 and body "{\"id\":\"pi_charge_1\",\"status\":\"succeeded\"}"
    When I charge 20691 to "pm_card_visa" with idempotency key "key-1" through Stripe
    Then Stripe received "amount=20691", "currency=eur", "payment_method=pm_card_visa" and "confirm=true"
    And Stripe received the idempotency key "key-1" and the secret key "sk_test_pickcar"
    And The Stripe operation succeeded with transaction "pi_charge_1"

  Scenario: A card declined by Stripe is a failed result, not an error
    Given Stripe answers "POST /v1/payment_intents" with status 402 and body "{\"error\":{\"type\":\"card_error\",\"code\":\"card_declined\",\"payment_intent\":{\"id\":\"pi_declined_1\",\"status\":\"requires_payment_method\"}}}"
    When I charge 20691 to "pm_card_declined" with idempotency key "key-1" through Stripe
    Then The Stripe operation failed with transaction "pi_declined_1"

  Scenario: A charge that needs customer authentication is not a success
    Given Stripe answers "POST /v1/payment_intents" with status 200 and body "{\"id\":\"pi_3ds_1\",\"status\":\"requires_action\"}"
    When I charge 20691 to "pm_card_authenticationRequired" with idempotency key "key-1" through Stripe
    Then The Stripe operation failed with transaction "pi_3ds_1"

  Scenario: A deposit hold creates a PaymentIntent with manual capture
    Given Stripe answers "POST /v1/payment_intents" with status 200 and body "{\"id\":\"pi_hold_1\",\"status\":\"requires_capture\"}"
    When I hold a deposit of 30000 on "pm_card_visa" through Stripe
    Then Stripe received "amount=30000", "payment_method=pm_card_visa" and "capture_method=manual"
    And The Stripe operation succeeded with transaction "pi_hold_1"

  Scenario: Capturing a deposit captures the held PaymentIntent
    Given Stripe answers "POST /v1/payment_intents/pi_hold_1/capture" with status 200 and body "{\"id\":\"pi_hold_1\",\"status\":\"succeeded\",\"latest_charge\":\"ch_capture_1\"}"
    When I capture 30000 of the Stripe hold "pi_hold_1"
    Then Stripe received "amount_to_capture=30000"
    And The Stripe operation succeeded with transaction "ch_capture_1"

  Scenario: Releasing a deposit cancels the held PaymentIntent
    Given Stripe answers "POST /v1/payment_intents/pi_hold_1/cancel" with status 200 and body "{\"id\":\"pi_hold_1\",\"status\":\"canceled\"}"
    When I release the Stripe hold "pi_hold_1"
    Then The Stripe operation succeeded with transaction "pi_hold_1:canceled"

  Scenario: A refund creates a Stripe refund of the charged PaymentIntent
    Given Stripe answers "POST /v1/refunds" with status 200 and body "{\"id\":\"re_1\",\"status\":\"succeeded\"}"
    When I refund 5000 of the Stripe charge "pi_charge_1"
    Then Stripe received "payment_intent=pi_charge_1" and "amount=5000"
    And The Stripe operation succeeded with transaction "re_1"

  Scenario Outline: A Stripe error other than a decline is reported as a provider failure
    Given Stripe answers "POST /v1/payment_intents" with status <status> and body "{\"error\":{\"type\":\"<type>\",\"message\":\"<message>\"}}"
    When I charge 20691 to "pm_card_visa" with idempotency key "key-1" through Stripe
    Then The Stripe operation fails with "Stripe could not process the request: <message>"

    Examples:
      | status | type                  | message                  |
      | 401    | invalid_request_error | Invalid API Key provided |
      | 500    | api_error             | Something went wrong     |

  Scenario: The Stripe gateway needs a secret key
    When I create the Stripe gateway without a secret key
    Then The Stripe operation fails with "pickcar.payments.stripe.secret-key is required to use Stripe"

  Scenario: A driver's payment is charged at Stripe and recorded with the Stripe id
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B84000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "8484AAA" for company "B84000001" with status "ACTIVE"
    And There is a booking of vehicle "8484AAA" by driver "driver@sample.app"
    And Stripe answers "POST /v1/payment_intents" with status 200 and body "{\"id\":\"pi_booking_1\",\"status\":\"succeeded\"}"
    And I act as the user "driver@sample.app"
    When The driver "driver@sample.app" pays 20691 for their booking with "pm_card_visa" through Stripe
    Then The booking of driver "driver@sample.app" has a "CHARGE" payment "SUCCEEDED" with Stripe transaction "pi_booking_1"

  Scenario: The application uses the simulated gateway unless Stripe is enabled
    Then The payment gateway in use is the simulated one
