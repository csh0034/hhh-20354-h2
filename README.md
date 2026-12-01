# HHH-20354 reproducer

Reproducer for [HHH-20354](https://hibernate.atlassian.net/browse/HHH-20354), based on the
`orm/hibernate-orm-7` template of [hibernate-test-case-templates](https://github.com/hibernate/hibernate-test-case-templates).
Only `ORMUnitTestCase` was changed.

A `@ColumnTransformer(read = ...)` expression on a column inside an `@Embeddable` is rendered
without the table alias. With a self-join this fails with an ambiguous column error.
The same column declared directly on the entity works and serves as the control case.

```
mvn test
mvn test -Dversion.org.hibernate.orm=8.0.0.CR1
```

| Test | Result |
|---|---|
| `directColumnJoinFetch` | passes |
| `embeddedColumnJoinFetch` | fails: `Ambiguous column name "EMAIL"` |
| `embeddedColumnEntityGraph` | fails: `Ambiguous column name "EMAIL"` |

Fails on 7.4.17.Final and 8.0.0.CR1 with this pom. It also fails on 6.6.45.Final with the `orm/hibernate-orm-6` template pom.
