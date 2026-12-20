Feature: Manage Incident
  In order to report problems with a rental and follow them up privately
  As the driver of a booking or the company that owns the vehicle
  I want to report incidents of my bookings and see only the incidents that concern me

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B30000003" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B40000004" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "7777GGG" for company "B30000003" with status "ACTIVE"
    And There is a booking of vehicle "7777GGG" by driver "driver@sample.app"
    And There is a booking of vehicle "7777GGG" by driver "other@sample.app"
    And The booking of driver "driver@sample.app" has status "ACTIVE"
    And The booking of driver "other@sample.app" has status "ACTIVE"
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And The booking of driver "other@sample.app" has a "BREAKDOWN" incident reported by "other@sample.app"

  Scenario: A driver reports an incident of their own booking
    Given I login as "driver@sample.app" with password "password"
    When I report a "ACCIDENT" incident described as "Rear bumper hit while parked" for the booking of driver "driver@sample.app"
    Then The response code is 201
    And The reported incident has type "ACCIDENT", status "OPEN" and reporter "driver@sample.app"

  Scenario: The resolution fields cannot be set when reporting an incident
    Given I login as "driver@sample.app" with password "password"
    When I report a "OTHER" incident for the booking of driver "driver@sample.app" already resolved with a deduction of 5000 cents
    Then The response code is 201
    And The reported incident has type "OTHER", status "OPEN" and reporter "driver@sample.app"
    And The reported incident has no resolution

  Scenario: An incident needs a description
    Given I login as "driver@sample.app" with password "password"
    When I report a "DAMAGE" incident described as "" for the booking of driver "driver@sample.app"
    Then The response code is 400
    And The error message is "must not be blank"

  # The booking of another driver is not visible (BookingRepository SpEL), so it cannot be referenced.
  # Companies will report incidents through the IncidentService (#144).
  Scenario: A driver cannot report an incident of another driver's booking
    Given I login as "driver@sample.app" with password "password"
    When I report a "DAMAGE" incident described as "Not my car" for the booking of driver "other@sample.app"
    Then The response code is 400
    And There is no incident described as "Not my car"

  # Validation rules of #145, also enforced over REST by the IncidentEventHandler
  Scenario: A driver cannot set the estimated cost of an incident
    Given I login as "driver@sample.app" with password "password"
    When I report a "DAMAGE" incident described as "Dent" with estimated cost 10000 for the booking of driver "driver@sample.app"
    Then The response code is 403
    And There is no incident described as "Dent"
    When I change the estimated cost of the incident of the booking of driver "driver@sample.app" to 10000
    Then The response code is 403

  Scenario: Incidents can only be reported on ACTIVE or COMPLETED bookings
    Given The booking of driver "driver@sample.app" has status "CONFIRMED"
    And I login as "driver@sample.app" with password "password"
    When I report a "DAMAGE" incident described as "Too early" for the booking of driver "driver@sample.app"
    Then The response code is 409
    And There is no incident described as "Too early"

  Scenario: An ADMIN sets the estimated cost of an incident
    Given I login as "admin@sample.app" with password "password"
    When I change the estimated cost of the incident of the booking of driver "driver@sample.app" to 12000
    Then The response code is 200
    And The incident of the booking of driver "driver@sample.app" has estimated cost 12000

  Scenario: An incident cannot be reported without logging in
    Given I'm not logged in
    When I report a "DAMAGE" incident described as "Scratch" for the booking of driver "driver@sample.app"
    Then The response code is 401

  Scenario: A driver retrieves the incident of their booking but not those of other drivers
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the incident of the booking of driver "driver@sample.app"
    Then The response code is 200
    When I retrieve the incident of the booking of driver "other@sample.app"
    Then The response code is 404

  Scenario Outline: Each user lists only the incidents that concern them
    Given I login as "<user>" with password "password"
    When I list the incidents
    Then The response code is 200
    And The incident list has <count> incidents

    Examples:
      | user              | count |
      | driver@sample.app | 1     |
      | owner@sample.app  | 2     |
      | rival@sample.app  | 0     |
      | admin@sample.app  | 2     |

  Scenario: The company finds the incidents of a booking of its vehicle
    Given I login as "owner@sample.app" with password "password"
    When I search the incidents of the booking of driver "other@sample.app"
    Then The response code is 200
    And The incident list has 1 incidents

  Scenario: An anonymous user cannot list incidents
    Given I'm not logged in
    When I list the incidents
    Then The response code is 401

  Scenario: Only the reporter can edit an incident
    Given I login as "owner@sample.app" with password "password"
    When I change the description of the incident of the booking of driver "driver@sample.app" to "Edited by the company"
    Then The response code is 403
    Given I login as "driver@sample.app" with password "password"
    When I change the description of the incident of the booking of driver "driver@sample.app" to "Scratch on the left door"
    Then The response code is 200
    And The incident of the booking of driver "driver@sample.app" is described as "Scratch on the left door"

  Scenario: Incidents cannot be deleted through the API
    Given I login as "driver@sample.app" with password "password"
    When I try to delete the incident of the booking of driver "driver@sample.app"
    Then The response code is 405
