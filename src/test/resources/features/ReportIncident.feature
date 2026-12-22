Feature: Report incident
  In order to get problems with a rental settled
  As the driver of a booking or the company that owns the vehicle
  I want to report incidents when the booking allows it and have the other party informed

  # Complements IncidentService.feature (#144) and ManageIncident.feature (#142), which already
  # cover the basic reporting by the driver and the company, the estimated cost rules, reporting
  # on another driver's booking and listing one's own incidents.

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B14800001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B14800002" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1480AAA" for company "B14800001" with status "ACTIVE"
    And There is a booking of vehicle "1480AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "ACTIVE"

  # Driver reporting

  Scenario: A driver reports a breakdown during the rental without photos and is not emailed
    Given I act as the user "driver@sample.app"
    When I report as driver a "BREAKDOWN" incident described as "Engine warning light" with 0 photos for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The last reported incident has type "BREAKDOWN", status "OPEN", reporter "driver@sample.app" and 0 photos
    And The driver "driver@sample.app" receives no incident report email

  Scenario Outline: A driver report with an invalid photo or description is rejected
    Given I act as the user "driver@sample.app"
    When I report as driver a "DAMAGE" incident with a <length> characters description and the photos "<photos>" for the booking of driver "driver@sample.app"
    Then The booking operation fails with "<message>"

    Examples:
      | length | photos                        | message                                          |
      | 20     | incidents/front.jpg,          | Every photo needs a storage path                 |
      | 2001   | incidents/front.jpg           | The description must be at most 2000 characters |

  Scenario: An incident with an unknown type is rejected over REST
    Given I login as "driver@sample.app" with password "password"
    When I report a "SPEEDING" incident described as "Not a real type" for the booking of driver "driver@sample.app"
    Then The response code is 400
    And There is no incident described as "Not a real type"

  # Company reporting

  Scenario: The company reports damage after the return and the driver is notified
    Given The booking of driver "driver@sample.app" has status "COMPLETED"
    And I act as the user "owner@sample.app"
    When I report as company a "DAMAGE" incident described as "Scratch on the rear bumper" with estimated cost 15000 for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The last reported incident has type "DAMAGE", status "OPEN", reporter "owner@sample.app" and 0 photos
    And The driver "driver@sample.app" receives an incident report email containing "Scratch on the rear bumper"
    And The driver "driver@sample.app" receives an incident report email containing "150.00 EUR"

  Scenario: The company reports a late return and the driver is notified
    Given The booking of driver "driver@sample.app" has status "COMPLETED"
    And I act as the user "owner@sample.app"
    When I report as company a "LATE_RETURN" incident described as "Returned 3 hours late" with estimated cost 4500 for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The driver "driver@sample.app" receives an incident report email containing "LATE_RETURN"

  Scenario: An ADMIN can report as the company
    Given I act as the user "admin@sample.app"
    When I report as company a "ACCIDENT" incident described as "Reported by support" with estimated cost 30000 for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The last reported incident has type "ACCIDENT", status "OPEN", reporter "admin@sample.app" and 0 photos
    And The driver "driver@sample.app" receives an incident report email containing "Reported by support"

  # Who and when can report

  Scenario Outline: The company cannot report incidents of bookings that are not ACTIVE or COMPLETED
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "owner@sample.app"
    When I report as company a "DAMAGE" incident described as "Too early" with estimated cost 1000 for the booking of driver "driver@sample.app"
    Then The booking operation fails with "Incidents can only be reported on ACTIVE or COMPLETED bookings"
    And The driver "driver@sample.app" receives no incident report email

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | CANCELLED       |

  Scenario: Another company cannot report and the driver is not notified
    Given I act as the user "rival@sample.app"
    When I report as company a "DAMAGE" incident described as "Not our car" with estimated cost 1000 for the booking of driver "driver@sample.app"
    Then The booking operation is denied
    And There is no incident described as "Not our car"
    And The driver "driver@sample.app" receives no incident report email

  Scenario: The driver sees the incident the company reported on their booking
    Given I act as the user "owner@sample.app"
    And I report as company a "DAMAGE" incident described as "Dent on the hood" with estimated cost 8000 for the booking of driver "driver@sample.app"
    And I login as "driver@sample.app" with password "password"
    When I list the incidents
    Then The response code is 200
    And The incident list has 1 incidents
    Given I login as "rival@sample.app" with password "password"
    When I list the incidents
    Then The response code is 200
    And The incident list has 0 incidents
