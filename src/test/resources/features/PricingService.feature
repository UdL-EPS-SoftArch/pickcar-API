Feature: Pricing service
  In order to know what a rental costs before and when booking it
  As the booking flow
  I want a breakdown of rental, extras, taxes, total and deposit for a vehicle and period

  Background:
    Given A vehicle priced at 8000 cents per day with a deposit of 20000 cents

  Scenario: Breakdown of a two-day rental with extras
    When I calculate the price from "2030-01-10T10:00:00Z" to "2030-01-12T10:00:00Z" with tax rate "0.21" and extras:
      | name       | priceCents | quantity |
      | GPS        | 500        | 1        |
      | Child seat | 300        | 2        |
    Then The price breakdown is 2 days at 8000, rental 16000, extras 1100, taxes 3591, total 20691 and deposit 20000

  Scenario Outline: Every started day is charged, with at least one day
    When I calculate the price from "<pickup>" to "<return>" with tax rate "0"
    Then The price breakdown is <days> days at 8000, rental <rental>, extras 0, taxes 0, total <rental> and deposit 20000

    Examples:
      | pickup               | return               | days | rental |
      | 2030-01-10T10:00:00Z | 2030-01-10T12:00:00Z | 1    | 8000   |
      | 2030-01-10T10:00:00Z | 2030-01-11T10:00:00Z | 1    | 8000   |
      | 2030-01-10T10:00:00Z | 2030-01-11T11:00:00Z | 2    | 16000  |

  Scenario: Taxes are rounded half up to the cent
    Given A vehicle priced at 1050 cents per day with a deposit of 0 cents
    When I calculate the price from "2030-01-10T10:00:00Z" to "2030-01-11T10:00:00Z" with tax rate "0.21"
    Then The price breakdown is 1 days at 1050, rental 1050, extras 0, taxes 221, total 1271 and deposit 0

  Scenario: The return time must be after the pickup time
    When I calculate the price from "2030-01-10T10:00:00Z" to "2030-01-10T10:00:00Z" with tax rate "0.21"
    Then The price calculation fails with "Return time must be after pickup time"

  Scenario: The tax rate must be between 0 and 1
    When I calculate the price from "2030-01-10T10:00:00Z" to "2030-01-11T10:00:00Z" with tax rate "1.5"
    Then The price calculation fails with "Tax rate must be between 0 and 1"

  Scenario: An extra must have a positive quantity
    When I calculate the price from "2030-01-10T10:00:00Z" to "2030-01-11T10:00:00Z" with tax rate "0.21" and extras:
      | name | priceCents | quantity |
      | GPS  | 500        | 0        |
    Then The price calculation fails with "Extras must have a name, a non-negative price and a positive quantity"
