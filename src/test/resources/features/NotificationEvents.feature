Feature: Notifications of the platform events
  In order to know what happens with my bookings, incidents and verifications
  As a driver or the owner of a rental company
  I want to be notified of every event that concerns me

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B15900001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1590AAA" for company "B15900001" with status "ACTIVE"
    And There is a booking of vehicle "1590AAA" by driver "driver@sample.app"

  # BOOKING_CONFIRMED and BOOKING_RECEIVED

  Scenario: Confirming a booking notifies the driver and the company
    Given I act as the user "driver@sample.app"
    When I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation succeeds
    And "driver@sample.app" has received "BOOKING_CONFIRMED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "BOOKING_RECEIVED" by "EMAIL, PUSH"
    And The "BOOKING_RECEIVED" notifications of "owner@sample.app" have "plate" "1590AAA"

  Scenario: A booking that could not be confirmed notifies nobody
    Given The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And I act as the user "driver@sample.app"
    When I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation fails with "hold of this booking has expired"
    And "driver@sample.app" has received "BOOKING_CONFIRMED" by ""
    And "owner@sample.app" has received "BOOKING_RECEIVED" by ""

  Scenario: The company can disable BOOKING_RECEIVED, which is not mandatory
    Given "owner@sample.app" has the "BOOKING_RECEIVED" notifications by "EMAIL" disabled
    And I login as "admin@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CONFIRMED"
    Then The response code is 200
    And "driver@sample.app" has received "BOOKING_CONFIRMED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "BOOKING_RECEIVED" by "PUSH"

  # BOOKING_CANCELLED and DEPOSIT_RELEASED

  Scenario: Cancelling a confirmed booking through the API notifies the driver and the company
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And "driver@sample.app" has received "BOOKING_CANCELLED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "BOOKING_CANCELLED" by "EMAIL, PUSH"
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by "EMAIL, PUSH"
    And The "DEPOSIT_RELEASED" notifications of "driver@sample.app" have "amountCents" "30000"

  Scenario: A cancellation by the company notifies the driver of the reason
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Engine failure"
    Then The booking operation succeeds
    And "driver@sample.app" has received "BOOKING_CANCELLED" by "EMAIL, PUSH"
    And The "BOOKING_CANCELLED" notifications of "driver@sample.app" have "reason" "Engine failure"
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by ""

  Scenario: The company is not notified of the cancellation of an unpaid booking
    Given I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And "driver@sample.app" has received "BOOKING_CANCELLED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "BOOKING_CANCELLED" by ""

  # INCIDENT_REPORTED, INCIDENT_RESOLVED and the deposit after an incident

  Scenario Outline: An incident reported through the API is notified to the other parties of the booking
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And I login as "<reporter>" with password "password"
    When I report a "DAMAGE" incident described as "Scratched door" for the booking of driver "driver@sample.app"
    Then The response code is 201
    And "driver@sample.app" has received "INCIDENT_REPORTED" by "<driver>"
    And "owner@sample.app" has received "INCIDENT_REPORTED" by "<owner>"

    Examples:
      | reporter          | driver      | owner       |
      | driver@sample.app |             | EMAIL, PUSH |
      | admin@sample.app  | EMAIL, PUSH | EMAIL, PUSH |

  # Companies report through the IncidentService: they cannot reference the booking over REST
  Scenario: An incident reported by the company is notified to the driver
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And I act as the user "owner@sample.app"
    When I report as company a "DAMAGE" incident described as "Scratched door" with estimated cost 5000 for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And "driver@sample.app" has received "INCIDENT_REPORTED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "INCIDENT_REPORTED" by ""

  Scenario Outline: Resolving the last incident notifies both parties, and the driver of what is released
    Given The booking of driver "driver@sample.app" has status "COMPLETED"
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <deduction> and resolution "Repair of the door"
    Then The booking operation succeeds
    And "driver@sample.app" has received "INCIDENT_RESOLVED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "INCIDENT_RESOLVED" by "EMAIL, PUSH"
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by "<released>"
    And The "DEPOSIT_RELEASED" notifications of "driver@sample.app" have "amountCents" "<amount>"

    Examples:
      | deduction | released    | amount |
      | 0         | EMAIL, PUSH | 30000  |
      | 5000      | EMAIL, PUSH | 25000  |
      | 30000     |             |        |

  # DRIVER_APPROVED, DRIVER_REJECTED, COMPANY_APPROVED and VEHICLE_REJECTED

  Scenario: Reviewing with the service notifies the reviewed users
    Given There is a driver profile for user "driver@sample.app"
    And There is a company with CIF "B15900002" owned by "owner@sample.app" with status "PENDING"
    And There is a vehicle with plate "1590BBB" for company "B15900001" with status "PENDING"
    And The licence front side of the driver profile for user "driver@sample.app" is uploaded
    And The licence back side of the driver profile for user "driver@sample.app" is uploaded
    And I am authenticated as an ADMIN
    When I approve the driver profile for user "driver@sample.app"
    And I approve the company with CIF "B15900002"
    And I reject the vehicle with plate "1590BBB" with reason "Blurry photos"
    Then "driver@sample.app" has received "DRIVER_APPROVED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "COMPANY_APPROVED" by "EMAIL, PUSH"
    And "owner@sample.app" has received "VEHICLE_REJECTED" by "EMAIL, PUSH"
    And The "VEHICLE_REJECTED" notifications of "owner@sample.app" have "reason" "Blurry photos"

  Scenario: A rejected driver is notified of the reason
    Given There is a driver profile for user "driver@sample.app"
    And I am authenticated as an ADMIN
    When I reject the driver profile for user "driver@sample.app" with reason "Expired licence"
    Then "driver@sample.app" has received "DRIVER_REJECTED" by "EMAIL, PUSH"
    And The "DRIVER_REJECTED" notifications of "driver@sample.app" have "reason" "Expired licence"

  # Over REST only the status of a vehicle can be reviewed: the others are read-only
  Scenario: Rejecting a vehicle through the API notifies the company
    Given There is a vehicle with plate "1590BBB" for company "B15900001" with status "PENDING"
    And I login as "admin@sample.app" with password "password"
    When I change the status of the vehicle with plate "1590BBB" to "REJECTED"
    Then The response code is 200
    And "owner@sample.app" has received "VEHICLE_REJECTED" by "EMAIL, PUSH"

  Scenario: A forbidden change of status notifies nobody
    Given There is a vehicle with plate "1590BBB" for company "B15900001" with status "PENDING"
    And I login as "owner@sample.app" with password "password"
    When I change the status of the vehicle with plate "1590BBB" to "REJECTED"
    Then The response code is 403
    And "owner@sample.app" has received "VEHICLE_REJECTED" by ""

  # The other events, as their recipient sees them in the API

  Scenario Outline: The recipient of an event finds its notification among the unread ones
    Given There is a driver profile for user "driver@sample.app"
    And The licence front side of the driver profile for user "driver@sample.app" is uploaded
    And The licence back side of the driver profile for user "driver@sample.app" is uploaded
    And There is a company with CIF "B15900002" owned by "owner@sample.app" with status "PENDING"
    And There is a vehicle with plate "1590BBB" for company "B15900001" with status "PENDING"
    And The booking of driver "driver@sample.app" has status "<booking>"
    And I act as the user "<actor>"
    When <event>
    And I login as "<recipient>" with password "password"
    And I list my unread notifications by "PUSH"
    Then The response code is 200
    And The unread count is 1
    And The notification list has only the titles "<title>"

    Examples:
      | booking         | actor             | event                                                                                                                                             | recipient         | title                   |
      | PENDING_PAYMENT | admin@sample.app  | I approve the driver profile for user "driver@sample.app"                                                                                         | driver@sample.app | Driver profile approved |
      | PENDING_PAYMENT | admin@sample.app  | I reject the driver profile for user "driver@sample.app" with reason "Expired licence"                                                            | driver@sample.app | Driver profile rejected |
      | PENDING_PAYMENT | admin@sample.app  | I approve the company with CIF "B15900002"                                                                                                        | owner@sample.app  | Company approved        |
      | PENDING_PAYMENT | admin@sample.app  | I reject the vehicle with plate "1590BBB" with reason "Blurry photos"                                                                             | owner@sample.app  | Vehicle rejected        |
      | PENDING_PAYMENT | driver@sample.app | I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"                                                            | owner@sample.app  | New booking received    |
      | PENDING_PAYMENT | driver@sample.app | I cancel the booking of driver "driver@sample.app"                                                                                                | driver@sample.app | Booking cancelled       |
      | ACTIVE          | owner@sample.app  | I report as company a "DAMAGE" incident described as "Scratched door" with estimated cost 5000 for the booking of driver "driver@sample.app"       | driver@sample.app | Incident reported       |

  Scenario Outline: Both parties find the resolution of an incident among the unread ones
    Given The booking of driver "driver@sample.app" has status "COMPLETED"
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "Old damage"
    And I login as "<recipient>" with password "password"
    And I list my unread notifications by "PUSH"
    Then The unread count is 1
    And The notification list has only the titles "Incident resolved"

    Examples:
      | recipient         |
      | driver@sample.app |
      | owner@sample.app  |
