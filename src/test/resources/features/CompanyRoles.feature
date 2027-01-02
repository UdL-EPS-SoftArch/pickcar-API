Feature: Role hierarchy and company roles
  In order to share the work of a rental company safely
  As a company owner
  I want each member of my staff to do only what their company role allows

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "rival@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B17100001" owned by "owner@sample.app" with status "APPROVED"
    And There is a company with CIF "B17100002" owned by "rival@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1710AAA" for company "B17100001" with status "ACTIVE"
    And There is a pickup point named "Lleida Centre" for company "B17100001"
    And There is a "FLEET_MANAGER" with email "manager@sample.app" in the staff of company "B17100001"
    And There is a "AGENT" with email "agent@sample.app" in the staff of company "B17100001"
    And There is a "ACCOUNTANT" with email "accountant@sample.app" in the staff of company "B17100001"
    And There is a "FLEET_MANAGER" with email "outsider@sample.app" in the staff of company "B17100002"

  # Role hierarchy

  Scenario Outline: A higher role includes the lower ones
    Given I act as the user "<user>"
    Then I am granted the roles "<roles>"

    Examples:
      | user              | roles                        |
      | admin@sample.app  | ADMIN, COMPANY_STAFF, DRIVER |
      | agent@sample.app  | COMPANY_STAFF, DRIVER        |
      | driver@sample.app | DRIVER                       |

  # Reading

  Scenario Outline: All the staff can see the company and its fleet
    Given I login as "<user>" with password "password"
    When I retrieve the company with CIF "B17100001"
    Then The response code is 200
    When I retrieve the pickup point named "Lleida Centre"
    Then The response code is 200
    When I list the vehicles
    Then The response code is 200
    And The list contains only the vehicles "1710AAA"

    Examples:
      | user                  |
      | manager@sample.app    |
      | agent@sample.app      |
      | accountant@sample.app |

  Scenario: The staff of another company cannot see the company nor its fleet
    Given I login as "outsider@sample.app" with password "password"
    When I retrieve the company with CIF "B17100001"
    Then The response code is 404
    When I retrieve the vehicle with plate "1710AAA"
    Then The response code is 404

  # Company data

  Scenario Outline: The staff cannot edit nor delete the company
    Given I login as "<user>" with password "password"
    When I set the address of the company with CIF "B17100001" to "Elsewhere 1"
    Then The response code is 403
    When I delete the company with CIF "B17100001"
    Then The response code is 403
    And The company with CIF "B17100001" has status "APPROVED"

    Examples:
      | user               |
      | manager@sample.app |
      | agent@sample.app   |

  Scenario: The owner can edit the company
    Given I login as "owner@sample.app" with password "password"
    When I set the address of the company with CIF "B17100001" to "Elsewhere 1"
    Then The response code is 200

  # Fleet

  Scenario: A fleet manager manages the fleet over the API
    Given I login as "manager@sample.app" with password "password"
    When I create a vehicle with plate "1710BBB" for company "B17100001" with status "PENDING"
    Then The response code is 201
    When I set "dailyPriceCents" of the vehicle with plate "1710AAA" to "9000"
    Then The response code is 200
    When I create a vehicle extra named "Child seat" for vehicle "1710AAA" priced 1500 cents per booking
    Then The response code is 201
    When I create a vehicle photo stored at "vehicles/1710AAA/front.jpg" for vehicle "1710AAA" with sort order 0
    Then The response code is 201
    When I delete the pickup point named "Lleida Centre"
    Then The response code is 204

  Scenario Outline: Other staff cannot manage the fleet over the API
    Given There is a vehicle extra named "Child seat" for vehicle "1710AAA"
    And There is a vehicle photo stored at "vehicles/1710AAA/front.jpg" for vehicle "1710AAA"
    And I login as "<user>" with password "password"
    When I create a vehicle with plate "1710BBB" for company "B17100001" with status "PENDING"
    Then The response code is 403
    When I set "dailyPriceCents" of the vehicle with plate "1710AAA" to "100"
    Then The response code is 403
    When I create a pickup point named "Lleida Station" for company "B17100001" at latitude 41.6206 and longitude 0.6330
    Then The response code is 403
    When I deactivate the pickup point named "Lleida Centre"
    Then The response code is 403
    When I delete the pickup point named "Lleida Centre"
    Then The response code is 403
    When I create a vehicle extra named "GPS" for vehicle "1710AAA" priced 500 cents per booking
    Then The response code is 403
    When I change the price of the vehicle extra named "Child seat" to 1 cents per booking
    Then The response code is 403
    When I delete the vehicle extra named "Child seat"
    Then The response code is 403
    When I create a vehicle photo stored at "vehicles/1710AAA/rear.jpg" for vehicle "1710AAA" with sort order 1
    Then The response code is 403
    When I change the sort order of the vehicle photo stored at "vehicles/1710AAA/front.jpg" to 5
    Then The response code is 403
    When I delete the vehicle photo stored at "vehicles/1710AAA/front.jpg"
    Then The response code is 403
    And The vehicle with plate "1710AAA" has a daily price of 8000 cents
    And There is no vehicle with plate "1710BBB"

    Examples:
      | user                  |
      | agent@sample.app      |
      | accountant@sample.app |

  Scenario: A fleet manager uses the fleet and pickup point services
    Given I act as the user "manager@sample.app"
    When I pause the vehicle with plate "1710AAA"
    Then The fleet operation succeeds
    When I add a pickup point named "Lleida Station" to company "B17100001"
    Then The pickup point operation succeeds

  Scenario Outline: The fleet and pickup point services reject <user>
    Given I act as the user "<user>"
    When I pause the vehicle with plate "1710AAA"
    Then The fleet operation fails with "Only the owner or a fleet manager of the company, or an ADMIN, can manage its fleet"
    When I add a pickup point named "Lleida Station" to company "B17100001"
    Then The pickup point operation fails with "Only the owner or a fleet manager of the company, or an ADMIN, can manage its pickup points"

    Examples:
      | user                  |
      | agent@sample.app      |
      | accountant@sample.app |
      | outsider@sample.app   |

  # Bookings and incidents

  Scenario: An agent cancels a booking on behalf of the company
    Given There is a booking of vehicle "1710AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "agent@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation succeeds
    And The driver "driver@sample.app" receives a cancellation email containing "the rental company"

  Scenario Outline: Other staff cannot cancel bookings
    Given There is a booking of vehicle "1710AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "<user>"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation is denied

    Examples:
      | user                  |
      | manager@sample.app    |
      | accountant@sample.app |

  Scenario Outline: Fleet managers and agents report incidents for the company
    Given There is a booking of vehicle "1710AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "COMPLETED"
    And I act as the user "<user>"
    When I report as company a "DAMAGE" incident described as "Dent" with estimated cost 10000 for the booking of driver "driver@sample.app"
    Then The booking operation succeeds

    Examples:
      | user               |
      | manager@sample.app |
      | agent@sample.app   |

  Scenario: An accountant sees the incidents but cannot report nor edit them
    Given There is a booking of vehicle "1710AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "COMPLETED"
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And I login as "accountant@sample.app" with password "password"
    When I retrieve the incident of the booking of driver "driver@sample.app"
    Then The response code is 200
    When I change the description of the incident of the booking of driver "driver@sample.app" to "Edited"
    Then The response code is 403
    Given I act as the user "accountant@sample.app"
    When I report as company a "DAMAGE" incident described as "Dent" with estimated cost 10000 for the booking of driver "driver@sample.app"
    Then The booking operation is denied

  # Staff

  Scenario Outline: The owner or an admin assigns and removes staff
    Given I act as the user "<user>"
    When I assign the user "driver@sample.app" to the staff of company "B17100001" as "AGENT"
    Then The staff operation succeeds
    And The user "driver@sample.app" has company role "AGENT" in company "B17100001"
    And The user with email "driver@sample.app" has role "COMPANY_STAFF" and status "PENDING_EMAIL"
    When I remove the user "driver@sample.app" from the staff of company "B17100001"
    Then The staff operation succeeds
    And The user "driver@sample.app" has no company role
    And The user with email "driver@sample.app" has role "DRIVER" and status "PENDING_EMAIL"

    Examples:
      | user             |
      | owner@sample.app |
      | admin@sample.app |

  Scenario Outline: <user> cannot assign nor remove the staff of the company
    Given I act as the user "<user>"
    When I assign the user "driver@sample.app" to the staff of company "B17100001" as "AGENT"
    Then The staff operation is denied
    When I remove the user "agent@sample.app" from the staff of company "B17100001"
    Then The staff operation is denied
    And The user "agent@sample.app" has company role "AGENT" in company "B17100001"

    Examples:
      | user               |
      | manager@sample.app |
      | rival@sample.app   |
      | driver@sample.app  |

  Scenario Outline: Invalid staff assignments are rejected
    Given I act as the user "owner@sample.app"
    When I assign the user "<assigned>" to the staff of company "B17100001" as "<role>"
    Then The staff operation fails with "<message>"

    Examples:
      | assigned            | role  | message                                        |
      | driver@sample.app   | OWNER | The OWNER role belongs to the company owner    |
      | owner@sample.app    | AGENT | The company owner cannot be part of its staff  |
      | admin@sample.app    | AGENT | An ADMIN cannot be part of the staff           |
      | outsider@sample.app | AGENT | The user already belongs to another company    |

  Scenario: Users cannot give themselves a company role
    Given I login as "driver@sample.app" with password "password"
    When I try to set company "B17100001" and company role "FLEET_MANAGER" to the user "driver@sample.app"
    Then The response code is 200
    And The user "driver@sample.app" has no company role

  Scenario: Staff cannot promote themselves
    Given I login as "agent@sample.app" with password "password"
    When I try to set company "B17100001" and company role "FLEET_MANAGER" to the user "agent@sample.app"
    Then The response code is 200
    And The user "agent@sample.app" has company role "AGENT" in company "B17100001"
