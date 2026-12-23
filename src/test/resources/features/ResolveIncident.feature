Feature: Resolve incident
  In order to close the incidents of a rental without surprises on the deposit
  As an ADMIN
  I want to review and resolve each incident exactly once while the deposit stays held until all are resolved

  # Complements IncidentService.feature (#144) and IncidentDeposit.feature (#146), which already cover
  # the basic review and resolution, the settlement with deductions, the deduction limits, negative
  # deductions, empty resolutions and the audit and emails of a resolution.

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B15100001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B15100002" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1510AAA" for company "B15100001" with status "ACTIVE"
    And There is a booking of vehicle "1510AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"

  # Deposit while incidents are open

  Scenario: The deposit is kept at check-out while an incident is under review
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |

  Scenario: The whole deposit is released when the last incident is resolved without deductions
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The booking of driver "driver@sample.app" has a "LATE_RETURN" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The "DAMAGE" incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the "DAMAGE" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "Normal wear"
    Then The booking operation succeeds
    And The "LATE_RETURN" incident of the booking of driver "driver@sample.app" has status "OPEN"
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |
    Given The "LATE_RETURN" incident of the booking of driver "driver@sample.app" is under review
    When I resolve the "LATE_RETURN" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "Within the courtesy time"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_RELEASE | SUCCEEDED | 30000       |

  Scenario: An open incident of another booking does not keep the deposit
    Given There is a booking of vehicle "1510AAA" by driver "other@sample.app"
    And The booking of driver "other@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_RELEASE | SUCCEEDED | 30000       |

  # Review and resolution

  Scenario Outline: An ADMIN takes an incident for review and resolves it with or without deduction
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "driver@sample.app"
    And I act as the user "admin@sample.app"
    When I take for review the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app"
    Then The booking operation succeeds
    And The incident of the booking of driver "driver@sample.app" has not been resolved
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <deduction> and resolution "<resolution>"
    Then The booking operation succeeds
    And The incident of the booking of driver "driver@sample.app" was resolved by "admin@sample.app" with deduction <deduction> and resolution "<resolution>"
    And "driver@sample.app" receives an incident resolution email for the booking of driver "driver@sample.app" containing "<email>"

    Examples:
      | deduction | resolution         | email                                      |
      | 5000      | Repair of the door | 50.00 EUR will be deducted                 |
      | 0         | Normal wear        | Nothing will be deducted from the deposit. |

  Scenario: An OPEN incident cannot be resolved without being reviewed first
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then The booking operation fails with "Only incidents UNDER_REVIEW can be resolved"
    And The incident of the booking of driver "driver@sample.app" has status "OPEN"
    And The incident of the booking of driver "driver@sample.app" has not been resolved
    And The incident of the booking of driver "driver@sample.app" has 0 "RESOLVE_INCIDENT" audit entries
    And "driver@sample.app" has received 0 incident resolution emails for the booking of driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has only the payments:
      | type         | status    | amountCents |
      | DEPOSIT_HOLD | SUCCEEDED | 30000       |

  # Invalid data

  Scenario: A resolution without a deduction amount is rejected
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" without a deduction amount
    Then The booking operation fails with "A deduction is required, 0 for none"
    And The incident of the booking of driver "driver@sample.app" has not been resolved

  Scenario: A resolution of more than 2000 characters is rejected
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with a resolution of 2001 characters
    Then The booking operation fails with "The resolution must be at most 2000 characters"
    And The incident of the booking of driver "driver@sample.app" has not been resolved
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with a resolution of 2000 characters
    Then The booking operation succeeds
    And The incident of the booking of driver "driver@sample.app" has status "RESOLVED"

  # Already resolved: repeating the resolution fails and has no further effects

  Scenario Outline: Resolving an incident again fails and changes nothing
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    And I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction <deduction> and resolution "<resolution>"
    Then The booking operation fails with "Only incidents UNDER_REVIEW can be resolved"
    And The incident of the booking of driver "driver@sample.app" was resolved by "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_CAPTURE | SUCCEEDED | 5000        |
      | DEPOSIT_RELEASE | SUCCEEDED | 25000       |
    And The incident of the booking of driver "driver@sample.app" has 1 "RESOLVE_INCIDENT" audit entries
    And "driver@sample.app" has received 1 incident resolution emails for the booking of driver "driver@sample.app"
    And "owner@sample.app" has received 1 incident resolution emails for the booking of driver "driver@sample.app"

    Examples:
      | deduction | resolution         |
      | 5000      | Repair of the door |
      | 9000      | Changed my mind    |

  Scenario: A resolved incident cannot be taken for review again
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    And I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "Normal wear"
    When I take for review the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app"
    Then The booking operation fails with "Only OPEN incidents can be taken for review"
    And The incident of the booking of driver "driver@sample.app" has status "RESOLVED"

  # Only admins

  Scenario Outline: Only an ADMIN acting on their own behalf can resolve an incident
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "<user>"
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "<admin>" with deduction 0 and resolution "Nothing to pay"
    Then The booking operation is denied
    And The incident of the booking of driver "driver@sample.app" has not been resolved

    Examples:
      | user              | admin             |
      | driver@sample.app | driver@sample.app |
      | driver@sample.app | admin@sample.app  |
      | rival@sample.app  | rival@sample.app  |
      | admin@sample.app  | owner@sample.app  |

  Scenario: An anonymous user can neither review nor resolve an incident
    Given The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I act as an anonymous user
    When I take for review the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app"
    Then The booking operation requires authentication
    When I resolve the incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "Nothing to pay"
    Then The booking operation requires authentication
    And The incident of the booking of driver "driver@sample.app" has status "OPEN"
