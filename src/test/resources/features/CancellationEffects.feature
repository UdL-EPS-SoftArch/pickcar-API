Feature: Cancellation effects
  In order to trust that a cancellation is recorded, notified and gives the vehicle back
  As a driver, a rental company or an admin
  I want every cancellation to be audited, refunded, emailed to the driver and to free the vehicle

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a driver profile for user "other@sample.app" with status "APPROVED"
    And There is a company with CIF "B94000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B94000002" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "9494AAA" for company "B94000001" with status "ACTIVE"
    And There is a booking of vehicle "9494AAA" by driver "driver@sample.app"

  # Cancellation recording: audit, refund payment and notification

  Scenario: A driver cancellation through the API is audited, refunded and emailed to the driver
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And There is an audit entry "CANCEL" for the booking of driver "driver@sample.app" by "driver@sample.app"
    And The audit entry "CANCEL" of the booking of driver "driver@sample.app" has details containing "refund: 10000 cents"
    And The booking of driver "driver@sample.app" has 1 "REFUND" payments with status "SUCCEEDED"
    And The driver "driver@sample.app" receives a cancellation email containing "cancelled by you"
    And The driver "driver@sample.app" receives a cancellation email containing "You will be refunded 100.00 EUR"

  Scenario: A driver cancellation through the service records the reason in the audit and the email
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason "Change of plans"
    Then The booking operation succeeds
    And The audit entry "CANCEL" of the booking of driver "driver@sample.app" has details containing "reason: Change of plans"
    And The driver "driver@sample.app" receives a cancellation email containing "Reason: Change of plans"
    And The driver "driver@sample.app" receives a cancellation email containing "You will be refunded 50.00 EUR"

  Scenario: A cancellation without refund is still audited and emailed
    Given I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The audit entry "CANCEL" of the booking of driver "driver@sample.app" has details containing "refund: 0 cents"
    And The driver "driver@sample.app" receives a cancellation email containing "This cancellation has no refund"

  Scenario: An admin cancellation is audited by the admin and emailed as cancelled by PickCar
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I login as "admin@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And There is an audit entry "CANCEL" for the booking of driver "driver@sample.app" by "admin@sample.app"
    And The driver "driver@sample.app" receives a cancellation email containing "cancelled by PickCar"

  Scenario Outline: A rejected cancellation is not recorded nor emailed
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I login as "<user>" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is <code>
    And There is no audit entry "CANCEL" for the booking of driver "driver@sample.app"
    And The driver "driver@sample.app" receives no cancellation email

    Examples:
      | status    | user              | code |
      | ACTIVE    | driver@sample.app | 400  |
      | CONFIRMED | other@sample.app  | 404  |

  # Cancelled booking freeing the vehicle

  Scenario: A confirmed booking cancelled through the API frees the vehicle for another driver
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The vehicle "9494AAA" is not available for the period of the booking of driver "driver@sample.app"
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The vehicle "9494AAA" is available for the period of the booking of driver "driver@sample.app"
    When I act as the user "other@sample.app"
    And I start a booking of vehicle "9494AAA" for driver "other@sample.app" starting in 3 days for 2 days
    Then The booking operation succeeds

  Scenario: A pending booking cancelled through the service frees the vehicle
    Given I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason ""
    Then The booking operation succeeds
    And The vehicle "9494AAA" is available for the period of the booking of driver "driver@sample.app"

  Scenario: A rejected cancellation keeps the vehicle held
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And I login as "other@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 404
    And The vehicle "9494AAA" is not available for the period of the booking of driver "driver@sample.app"

  # Company cancellation: full refund, reason required

  Scenario: The company cancels with a full refund, frees the vehicle and the driver is told why
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 2 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was cancelled by "owner@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" was refunded 10000 cents
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
    And The vehicle "9494AAA" is available for the period of the booking of driver "driver@sample.app"
    And There is an audit entry "CANCEL" for the booking of driver "driver@sample.app" by "owner@sample.app"
    And The audit entry "CANCEL" of the booking of driver "driver@sample.app" has details containing "reason: Vehicle damaged"
    And The driver "driver@sample.app" receives a cancellation email containing "cancelled by the rental company"
    And The driver "driver@sample.app" receives a cancellation email containing "Reason: Vehicle damaged"

  Scenario: An admin cancels as the company with a full refund
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 2 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I act as the user "admin@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Fleet maintenance"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was cancelled by "admin@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" was refunded 10000 cents

  Scenario: The company reason cannot be only blank spaces
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "   "
    Then The booking operation fails with "A reason is required to cancel a booking as a company"

  Scenario: The company reason is at most 500 characters
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with a reason of 501 characters
    Then The booking operation fails with "The cancellation reason must be at most 500 characters"
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"

  Scenario: A company cancellation without a reason moves no money and is not recorded
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason ""
    Then The booking operation fails with "A reason is required to cancel a booking as a company"
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
    And There is no audit entry "CANCEL" for the booking of driver "driver@sample.app"
    And The driver "driver@sample.app" receives no cancellation email

  Scenario: Another company cannot cancel the booking
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "rival@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation is denied
    And The vehicle "9494AAA" is not available for the period of the booking of driver "driver@sample.app"
    And There is no audit entry "CANCEL" for the booking of driver "driver@sample.app"
