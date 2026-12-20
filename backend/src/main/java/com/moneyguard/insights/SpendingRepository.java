package com.moneyguard.insights;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.transactions.TransactionRepository.CurrencyTotal;

/** The fixed set of questions the database can answer. Every one is limited to the filter's user. */
public interface SpendingRepository extends Repository<Transaction, UUID> {

	/** Part of the spending; name is null for expenses without a category. */
	record Share(String name, BigDecimal total, long count) {
	}

	String MATCHES = """
			 where t.user.id = :#{#f.userId()} and t.txnDate between :#{#f.from()} and :#{#f.to()}
			and (:#{#f.anyCategory()} = true or c.id in :#{#f.ids()})
			and concat(' ', lower(coalesce(t.merchant, '')), ' ') like :#{#f.merchantPattern()} escape '!'
			and (:#{#f.anyMode()} = true or t.paymentMode = :#{#f.mode()}) """;

	String SHARE = "select new com.moneyguard.insights.SpendingRepository$Share(";

	String VIEW = """
			select new com.moneyguard.transactions.ExpenseView(
				t.id, t.amount, t.currency, t.merchant, c.name, t.txnDate, t.paymentMode)
			from Transaction t left join t.category c""";

	@Query("""
			select new com.moneyguard.transactions.TransactionRepository$CurrencyTotal(
				t.currency, sum(t.amount), count(t))
			from Transaction t left join t.category c""" + MATCHES + "group by t.currency order by t.currency")
	List<CurrencyTotal> totals(SpendingFilter f);

	/** By top-level category, sub-categories included. */
	@Query(SHARE + """
			coalesce(p.name, c.name), sum(t.amount), count(t))
			from Transaction t left join t.category c left join c.parent p""" + MATCHES + """
			and t.currency = :currency group by coalesce(p.name, c.name)
			order by sum(t.amount) desc, coalesce(p.name, c.name)""")
	List<Share> byCategory(SpendingFilter f, String currency);

	@Query(SHARE + """
			c.name, sum(t.amount), count(t)) from Transaction t left join t.category c""" + MATCHES + """
			and t.currency = :currency group by c.name order by sum(t.amount) desc, c.name""")
	List<Share> bySubCategory(SpendingFilter f, String currency);

	@Query(SHARE + """
			max(t.merchant), sum(t.amount), count(t)) from Transaction t left join t.category c""" + MATCHES + """
			and t.merchant is not null and t.currency = :currency group by lower(t.merchant)
			order by sum(t.amount) desc, lower(t.merchant)""")
	List<Share> topShops(SpendingFilter f, String currency, Limit limit);

	@Query(VIEW + MATCHES + "and t.currency = :currency order by t.amount desc, t.txnDate desc")
	List<ExpenseView> biggest(SpendingFilter f, String currency, Limit limit);

	@Query("select min(t.txnDate) from Transaction t where t.user.id = :userId")
	LocalDate firstDay(UUID userId);

	@Query(VIEW + MATCHES + "order by t.txnDate desc, t.createdAt desc")
	List<ExpenseView> latest(SpendingFilter f, Limit limit);
}
