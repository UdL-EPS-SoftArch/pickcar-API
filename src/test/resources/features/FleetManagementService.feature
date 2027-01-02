Feature: Fleet management service
  In order to keep my rental offer up to date
  As a company owner
  I want to add, update, pause, resume, retire and resubmit the vehicles of my fleet

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "another@sample.app" and password "password"
    And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B87654321" owned by "another@sample.app" with status "APPROVED"
    And There is a company with CIF "B11111111" owned by "owner@sample.app" with status "PENDING"
    And There is a pickup point named "Lleida Centre" for company "B12345678"
    And There is a pickup point named "Girona Centre" for company "B87654321"

  Scenario: The owner of an approved company adds a vehicle
    Given I act as the user "owner@sample.app"
    When I add a vehicle with plate " 1234abc " to company "B12345678" at pickup point "Lleida Centre"
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has status "PENDING"
    And The vehicle with plate "1234ABC" belongs to company "B12345678"

  Scenario: A company that is not approved cannot add vehicles
    Given I act as the user "owner@sample.app"
    When I add a vehicle with plate "1234ABC" to company "B11111111"
    Then The fleet operation fails with "Only APPROVED companies can add vehicles"
    And There is no vehicle with plate "1234ABC"

  Scenario: Only the company owner or an admin can manage its fleet
    Given I act as the user "another@sample.app"
    When I add a vehicle with plate "1234ABC" to company "B12345678"
    Then The fleet operation fails with "Only the owner or a fleet manager of the company, or an ADMIN, can manage its fleet"
    And There is no vehicle with plate "1234ABC"

  Scenario: An admin can manage the fleet of any company
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And I act as the user "admin@sample.app"
    When I pause the vehicle with plate "1234ABC"
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has status "PAUSED"

  Scenario: Plates are unique regardless of case
    Given There is a vehicle with plate "1234ABC" for company "B87654321"
    And I act as the user "owner@sample.app"
    When I add a vehicle with plate "1234abc" to company "B12345678"
    Then The fleet operation fails with "Plate already registered"

  Scenario: The pickup point must belong to the company
    Given I act as the user "owner@sample.app"
    When I add a vehicle with plate "1234ABC" to company "B12345678" at pickup point "Girona Centre"
    Then The fleet operation fails with "The pickup point does not belong to the company"
    And There is no vehicle with plate "1234ABC"

  Scenario: Vehicle data is validated
    Given I act as the user "owner@sample.app"
    When I add a vehicle with plate "1234ABC" and 0 seats to company "B12345678"
    Then The fleet operation fails with "must be greater than 0"
    And There is no vehicle with plate "1234ABC"

  Scenario: The owner updates a vehicle
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And I act as the user "owner@sample.app"
    When I update the daily price of the vehicle with plate "1234ABC" to 9500 cents
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has a daily price of 9500 cents

  Scenario: A vehicle cannot take the plate of another vehicle
    Given There is a vehicle with plate "1234ABC" for company "B12345678"
    And There is a vehicle with plate "5678DEF" for company "B87654321"
    And I act as the user "owner@sample.app"
    When I change the plate of the vehicle with plate "1234ABC" to "5678def"
    Then The fleet operation fails with "Plate already registered"

  Scenario Outline: Pause, resume and retire a vehicle
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "<from>"
    And I act as the user "owner@sample.app"
    When I <action> the vehicle with plate "1234ABC"
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has status "<to>"

    Examples:
      | from   | action | to      |
      | ACTIVE | pause  | PAUSED  |
      | PAUSED | resume | ACTIVE  |
      | ACTIVE | retire | RETIRED |
      | PAUSED | retire | RETIRED |

  Scenario Outline: Invalid lifecycle changes are rejected
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "<from>"
    And I act as the user "owner@sample.app"
    When I <action> the vehicle with plate "1234ABC"
    Then The fleet operation fails with "<message>"
    And The vehicle with plate "1234ABC" has status "<from>"

    Examples:
      | from    | action   | message                                       |
      | PENDING | pause    | Only ACTIVE vehicles can be paused            |
      | ACTIVE  | resume   | Only PAUSED vehicles can be resumed           |
      | PENDING | retire   | Only ACTIVE or PAUSED vehicles can be retired |
      | ACTIVE  | resubmit | Only REJECTED vehicles can be resubmitted     |

  Scenario: A vehicle cannot be resumed while its company is not approved
    Given There is a vehicle with plate "1234ABC" for company "B11111111" with status "PAUSED"
    And I act as the user "owner@sample.app"
    When I resume the vehicle with plate "1234ABC"
    Then The fleet operation fails with "A vehicle can only be resumed when its company is APPROVED"
    And The vehicle with plate "1234ABC" has status "PAUSED"

  Scenario: A rejected vehicle is resubmitted with new documents
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "REJECTED"
    And There is a document with file name "itv.pdf" uploaded by "owner@sample.app"
    And I act as the user "owner@sample.app"
    When I resubmit the vehicle with plate "1234ABC" with the document "itv.pdf"
    Then The fleet operation succeeds
    And The vehicle with plate "1234ABC" has status "PENDING"
    And The document "itv.pdf" is linked to the vehicle with plate "1234ABC"

  Scenario: A rejected vehicle cannot be resubmitted without documents
    Given There is a vehicle with plate "1234ABC" for company "B12345678" with status "REJECTED"
    And I act as the user "owner@sample.app"
    When I resubmit the vehicle with plate "1234ABC"
    Then The fleet operation fails with "At least one document is required"
    And The vehicle with plate "1234ABC" has status "REJECTED"
