Feature: Cancellation service
  In order to get my money back fairly when plans change
  As a driver or a rental company
  I want bookings to be cancelled with a refund by policy, or a full refund when the company cancels

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a company with CIF "B86000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B86000002" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "8686AAA" for company "B86000001" with status "ACTIVE"
    And There is a booking of vehicle "8686AAA" by driver "driver@sample.app"

  # RefundCalculator

  Scenario Outline: The refund depends on the policy and the hours left until pickup
    When I calculate the refund of a "<policy>" booking of 10000 cents cancelled <hours> hours before pickup
    Then The calculated refund is <refund> cents

    Examples:
      | policy   | hours | refund |
      | FLEXIBLE | 24    | 10000  |
      | FLEXIBLE | 23    | 0      |
      | STRICT   | 168   | 10000  |
      | STRICT   | 167   | 5000   |
      | STRICT   | 48    | 5000   |
      | STRICT   | 47    | 0      |
      | STRICT   | -1    | 0      |

  # cancelBooking by the driver

  Scenario Outline: A driver cancels a confirmed booking and is refunded by policy
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in <hours> hours
    And The booking of driver "driver@sample.app" has cancellation policy "<policy>"
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason "Change of plans"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of <refund> cents
    And The booking of driver "driver@sample.app" has cancellation reason "Change of plans"

    Examples:
      | policy   | hours | refund |
      | FLEXIBLE | 48    | 10000  |
      | FLEXIBLE | 12    | 0      |
      | STRICT   | 72    | 5000   |

  Scenario: A driver cancels a pending booking without a refund
    Given I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason ""
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 0 cents

  Scenario Outline: A driver cannot cancel a booking that is not pending payment or confirmed
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason "Change of plans"
    Then The booking operation fails with "Invalid status transition: <status> -> CANCELLED"

    Examples:
      | status    |
      | ACTIVE    |
      | COMPLETED |
      | CANCELLED |
      | EXPIRED   |

  Scenario: A driver cannot cancel another driver's booking
    Given I act as the user "other@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason "Not mine"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "driver@sample.app" has stored status "PENDING_PAYMENT"

  # CompanyCancellationService

  Scenario: The company cancels a confirmed booking with a full refund
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 2 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was cancelled by "owner@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" has cancellation reason "Vehicle damaged"

  Scenario: The company must give a reason to cancel
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason ""
    Then The booking operation fails with "A reason is required to cancel a booking as a company"
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"

  Scenario: The company can only cancel confirmed bookings
    Given I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation fails with "A company can only cancel CONFIRMED bookings"

  Scenario Outline: Only the company of the vehicle can cancel as a company
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "<user>"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation is denied
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"

    Examples:
      | user              |
      | rival@sample.app  |
      | driver@sample.app |
