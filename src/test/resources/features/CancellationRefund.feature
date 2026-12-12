Feature: Cancellation refund
  In order to decide whether to cancel a booking knowing what I will get back
  As a driver
  I want to see the refund before cancelling, be refunded by policy, and keep my booking if I decline

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B91000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "9191AAA" for company "B91000001" with status "ACTIVE"
    And There is a booking of vehicle "9191AAA" by driver "driver@sample.app"

  # Refund calculation (FLEXIBLE / STRICT at the boundaries of each window)

  Scenario Outline: A driver cancelling through the API is refunded by policy and timing
    Given The booking of driver "driver@sample.app" is confirmed with a total of <total> cents and pickup in <hours> hours
    And The booking of driver "driver@sample.app" has cancellation policy "<policy>"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of <total>
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of <refund> cents
    And The booking of driver "driver@sample.app" was refunded <refund> cents

    Examples:
      | policy   | total | hours | refund |
      | FLEXIBLE | 10000 | 24    | 10000  |
      | FLEXIBLE | 10000 | 23    | 0      |
      | STRICT   | 10000 | 168   | 10000  |
      | STRICT   | 10000 | 167   | 5000   |
      | STRICT   | 9999  | 48    | 4999   |
      | STRICT   | 10000 | 47    | 0      |

  # Refund preview before confirmation (GET /bookings/{id} -> refundPreviewCents)

  Scenario Outline: A driver sees the refund they would get before cancelling
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in <hours> hours
    And The booking of driver "driver@sample.app" has cancellation policy "<policy>"
    And I login as "driver@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200
    And The booking refund preview is <refund> cents

    Examples:
      | policy   | hours | refund |
      | FLEXIBLE | 48    | 10000  |
      | FLEXIBLE | 12    | 0      |
      | STRICT   | 200   | 10000  |
      | STRICT   | 72    | 5000   |

  Scenario: The preview of an unpaid pending booking is no refund
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200
    And The booking refund preview is 0 cents

  Scenario Outline: A booking that can no longer be cancelled has no refund preview
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I login as "driver@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200
    And The booking has no refund preview

    Examples:
      | status    |
      | ACTIVE    |
      | COMPLETED |
      | CANCELLED |
      | EXPIRED   |

  Scenario: An admin sees the refund preview of a driver's booking
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And I login as "admin@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200
    And The booking refund preview is 5000 cents

  Scenario: Another driver cannot see the refund preview
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And I login as "other@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 404

  Scenario: The refund preview is the refund the driver gets when confirming the cancellation
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "driver@sample.app" with password "password"
    And I retrieve the booking of driver "driver@sample.app"
    And The booking refund preview is 5000 cents
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking has no refund preview
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 5000 cents
    And The booking of driver "driver@sample.app" was refunded 5000 cents

  # Driver declining the cancellation after the preview

  Scenario: A driver who declines after the preview keeps the booking and no money moves
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 12 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "driver@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200
    And The booking refund preview is 0 cents
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    And The booking of driver "driver@sample.app" has no cancellation recorded
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
    And The vehicle "9191AAA" is not available for the period of the booking of driver "driver@sample.app"

  Scenario: A driver who declined can still cancel later with the refund previewed
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "driver@sample.app" with password "password"
    And I retrieve the booking of driver "driver@sample.app"
    And The booking refund preview is 10000 cents
    And The booking of driver "driver@sample.app" has no cancellation recorded
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" was refunded 10000 cents
