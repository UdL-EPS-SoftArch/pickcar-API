Feature: Incident service
  In order to report problems with a rental and get them settled
  As the driver of a booking, the company that owns the vehicle or an ADMIN
  I want to report incidents of ACTIVE or COMPLETED bookings and have an ADMIN review and resolve them

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B14400001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B14400002" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1440AAA" for company "B14400001" with status "ACTIVE"
    And There is a booking of vehicle "1440AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "COMPLETED"

  # reportIncidentDriver

  Scenario Outline: A driver reports an incident of their ACTIVE or COMPLETED booking
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I report as driver a "DAMAGE" incident described as "Scratch on the door" with 2 photos for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The last reported incident has type "DAMAGE", status "OPEN", reporter "driver@sample.app" and 2 photos
    And The last reported incident has no estimated cost

    Examples:
      | status    |
      | ACTIVE    |
      | COMPLETED |

  Scenario Outline: Incidents can only be reported on ACTIVE or COMPLETED bookings
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I report as driver a "DAMAGE" incident described as "Too early" with 0 photos for the booking of driver "driver@sample.app"
    Then The booking operation fails with "Incidents can only be reported on ACTIVE or COMPLETED bookings"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | CANCELLED       |

  Scenario: An incident needs a description
    Given I act as the user "driver@sample.app"
    When I report as driver a "DAMAGE" incident described as "" with 0 photos for the booking of driver "driver@sample.app"
    Then The booking operation fails with "A description is required"

  Scenario: A driver cannot report an incident of another driver's booking
    Given I act as the user "other@sample.app"
    When I report as driver a "DAMAGE" incident described as "Not my car" with 0 photos for the booking of driver "driver@sample.app"
    Then The booking operation is denied

  Scenario: An anonymous user cannot report an incident
    Given I act as an anonymous user
    When I report as driver a "DAMAGE" incident described as "Scratch" with 0 photos for the booking of driver "driver@sample.app"
    Then The booking operation requires authentication

  # reportIncidentCompany

  Scenario: The company reports an incident with an estimated cost
    Given I act as the user "owner@sample.app"
    When I report as company a "LATE_RETURN" incident described as "Returned 5 hours late" with estimated cost 25000 for the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The last reported incident has type "LATE_RETURN", status "OPEN", reporter "owner@sample.app" and 0 photos
    And The last reported incident has estimated cost 25000

  Scenario Outline: The estimated cost must be positive
    Given I act as the user "owner@sample.app"
    When I report as company a "DAMAGE" incident described as "Dent" with estimated cost <cost> for the booking of driver "driver@sample.app"
    Then The booking operation fails with "The estimated cost must be positive"

    Examples:
      | cost |
      | 0    |
      | -100 |

  Scenario Outline: Only the company of the vehicle or an ADMIN can report as company and set the estimated cost
    Given I act as the user "<user>"
    When I report as company a "DAMAGE" incident described as "Dent" with estimated cost 10000 for the booking of driver "driver@sample.app"
    Then The booking operation is denied

    Examples:
      | user              |
      | driver@sample.app |
      | rival@sample.app  |

  # takeForReview

  Scenario: An ADMIN takes an open incident for review
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And I act as the user "admin@sample.app"
    When I take for review the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app"
    Then The booking operation succeeds
    And The incident of the booking of driver "driver@sample.app" has status "UNDER_REVIEW"

  Scenario: Only OPEN incidents can be taken for review
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I take for review the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app"
    Then The booking operation fails with "Only OPEN incidents can be taken for review"

  Scenario Outline: Only an ADMIN acting on their own behalf can review an incident
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And I act as the user "<user>"
    When I take for review the incident of the booking of driver "driver@sample.app" as admin "<admin>"
    Then The booking operation is denied
    And The incident of the booking of driver "driver@sample.app" has status "OPEN"

    Examples:
      | user             | admin            |
      | owner@sample.app | owner@sample.app |
      | admin@sample.app | owner@sample.app |

  # resolveIncident

  Scenario: An ADMIN resolves an incident under review with a deduction
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 20000
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then The booking operation succeeds
    And The incident of the booking of driver "driver@sample.app" was resolved by "admin@sample.app" with deduction 5000 and resolution "Repair of the door"

  Scenario: An incident must be under review to be resolved
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "Nothing to pay"
    Then The booking operation fails with "Only incidents UNDER_REVIEW can be resolved"

  Scenario Outline: A resolution needs a text and a non-negative deduction
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <deduction> and resolution "<resolution>"
    Then The booking operation fails with "<message>"
    And The incident of the booking of driver "driver@sample.app" has status "UNDER_REVIEW"

    Examples:
      | deduction | resolution | message                          |
      | -1        | Repair     | The deduction cannot be negative |
      | 0         |            | A resolution is required         |

  Scenario: Only an ADMIN can resolve an incident
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "owner@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "owner@sample.app" with deduction 0 and resolution "Nothing to pay"
    Then The booking operation is denied
