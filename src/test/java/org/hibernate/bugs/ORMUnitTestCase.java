package org.hibernate.bugs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.cfg.AvailableSettings;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HHH-20354: the {@code @ColumnTransformer(read)} expression is not qualified with the table alias
 * when the column is declared inside an {@code @Embeddable}. A self-join then fails with an
 * ambiguous column error.
 * <p>
 * The same mapping with the column declared directly on the entity works (control case).
 */
@JiraKey("HHH-20354")
@DomainModel(
		annotatedClasses = {
				ORMUnitTestCase.DirectLog.class,
				ORMUnitTestCase.EmbeddedLog.class
		}
)
@ServiceRegistry(
		settings = {
				@Setting(name = AvailableSettings.SHOW_SQL, value = "true"),
				@Setting(name = AvailableSettings.FORMAT_SQL, value = "true"),
		}
)
@SessionFactory
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ORMUnitTestCase {

	@BeforeAll
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.persist( new DirectLog( "p1", "parent@test.com", null ) );
			session.persist( new DirectLog( "c1", "child@test.com", "p1" ) );
			session.persist( new EmbeddedLog( "p1", "parent@test.com", null ) );
			session.persist( new EmbeddedLog( "c1", "child@test.com", "p1" ) );
		} );
	}

	// Control: column declared directly on the entity -> passes
	@Test
	void directColumnJoinFetch(SessionFactoryScope scope) {
		scope.inSession( session -> {
			DirectLog parent = session.createSelectionQuery(
					"select l from DirectLog l left join fetch l.children where l.id = 'p1'", DirectLog.class )
					.getSingleResult();
			assertThat( parent.email ).isEqualTo( "PARENT@TEST.COM" );
			assertThat( parent.children ).extracting( c -> c.email ).containsExactly( "CHILD@TEST.COM" );
		} );
	}

	// Bug: column declared inside an @Embeddable -> read expression rendered without alias
	@Test
	void embeddedColumnJoinFetch(SessionFactoryScope scope) {
		scope.inSession( session -> {
			EmbeddedLog parent = session.createSelectionQuery(
					"select l from EmbeddedLog l left join fetch l.children where l.id = 'p1'", EmbeddedLog.class )
					.getSingleResult();
			assertThat( parent.buyer.email ).isEqualTo( "PARENT@TEST.COM" );
			assertThat( parent.children ).extracting( c -> c.buyer.email ).containsExactly( "CHILD@TEST.COM" );
		} );
	}

	@Test
	void embeddedColumnEntityGraph(SessionFactoryScope scope) {
		scope.inSession( session -> {
			var graph = session.createEntityGraph( EmbeddedLog.class );
			graph.addAttributeNodes( "children" );
			EmbeddedLog parent = session.find( EmbeddedLog.class, "p1",
					Map.of( "jakarta.persistence.fetchgraph", graph ) );
			assertThat( parent.buyer.email ).isEqualTo( "PARENT@TEST.COM" );
			assertThat( parent.children ).extracting( c -> c.buyer.email ).containsExactly( "CHILD@TEST.COM" );
		} );
	}

	@Entity(name = "DirectLog")
	@Table(name = "direct_log")
	static class DirectLog {
		@Id
		String id;

		@Column(name = "email")
		@ColumnTransformer(read = "upper(email)")
		String email;

		@Column(name = "parent_id")
		String parentId;

		@OneToMany
		@JoinColumn(name = "parent_id", referencedColumnName = "id", insertable = false, updatable = false)
		List<DirectLog> children = new ArrayList<>();

		DirectLog() {
		}

		DirectLog(String id, String email, String parentId) {
			this.id = id;
			this.email = email;
			this.parentId = parentId;
		}
	}

	@Embeddable
	static class Buyer {
		@Column(name = "email")
		@ColumnTransformer(read = "upper(email)")
		String email;

		Buyer() {
		}

		Buyer(String email) {
			this.email = email;
		}
	}

	@Entity(name = "EmbeddedLog")
	@Table(name = "embedded_log")
	static class EmbeddedLog {
		@Id
		String id;

		@Embedded
		Buyer buyer;

		@Column(name = "parent_id")
		String parentId;

		@OneToMany
		@JoinColumn(name = "parent_id", referencedColumnName = "id", insertable = false, updatable = false)
		List<EmbeddedLog> children = new ArrayList<>();

		EmbeddedLog() {
		}

		EmbeddedLog(String id, String email, String parentId) {
			this.id = id;
			this.buyer = new Buyer( email );
			this.parentId = parentId;
		}
	}
}
