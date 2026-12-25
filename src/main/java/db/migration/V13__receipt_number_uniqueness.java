package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Receipt numbers can no longer repeat (Dec 2026). Runs once, automatically, at the first start-up.
 *
 *  1. Merges duplicate receipt_sequence rows for the same branch prefix and year (keeps the
 *     highest counter), because those duplicates made every later receipt of that branch fail.
 *  2. Moves each counter up to the highest receipt number already issued with that prefix/year,
 *     so the next number can never collide with an old receipt.
 *  3. Adds a unique rule on receipt_sequence(branch_code, year).
 *  4. Adds a unique rule on fee_submission.receipt_no - ONLY if no duplicate receipt numbers
 *     exist today. If some do, they are listed in the log ("RECEIPT-DUPLICATES") and left
 *     untouched (renumbering printed receipts is a decision for the school); the lock in
 *     ReceiptNumberService still prevents new duplicates. Clean them up, then add the rule with
 *     the SQL shown in docs/deployment/receipt-numbers.md.
 */
public class V13__receipt_number_uniqueness extends BaseJavaMigration {

    private static final Logger log = LoggerFactory.getLogger(V13__receipt_number_uniqueness.class);

    @Override
    public void migrate(Context context) throws Exception {
        Connection c = context.getConnection();

        // 1. merge duplicate counter rows
        List<Object[]> dups = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT branch_code, year, MAX(current_value), MIN(id) FROM receipt_sequence "
                     + "GROUP BY branch_code, year HAVING COUNT(*) > 1")) {
            while (rs.next()) dups.add(new Object[]{rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getLong(4)});
        }
        for (Object[] d : dups) {
            try (PreparedStatement up = c.prepareStatement("UPDATE receipt_sequence SET current_value = ? WHERE id = ?");
                 PreparedStatement del = c.prepareStatement("DELETE FROM receipt_sequence WHERE branch_code = ? AND year = ? AND id <> ?")) {
                up.setInt(1, (Integer) d[2]);
                up.setLong(2, (Long) d[3]);
                up.executeUpdate();
                del.setString(1, (String) d[0]);
                del.setInt(2, (Integer) d[1]);
                del.setLong(3, (Long) d[3]);
                int removed = del.executeUpdate();
                log.warn("V13: merged {} duplicate receipt counter row(s) for {}/{} (counter kept at {})", removed, d[0], d[1], d[2]);
            }
        }

        // 2. counters never behind the receipts already issued
        List<Object[]> seqs = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, branch_code, year, current_value FROM receipt_sequence")) {
            while (rs.next()) seqs.add(new Object[]{rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getInt(4)});
        }
        for (Object[] s : seqs) {
            String head = s[1] + "/" + s[2] + "/";
            long maxIssued = 0;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT MAX(CAST(SUBSTRING(receipt_no, ?) AS UNSIGNED)) FROM fee_submission WHERE LEFT(receipt_no, ?) = ?")) {
                ps.setInt(1, head.length() + 1);
                ps.setInt(2, head.length());
                ps.setString(3, head);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) maxIssued = rs.getLong(1);
                }
            }
            if (maxIssued > (Integer) s[3]) {
                try (PreparedStatement up = c.prepareStatement("UPDATE receipt_sequence SET current_value = ? WHERE id = ?")) {
                    up.setLong(1, maxIssued);
                    up.setLong(2, (Long) s[0]);
                    up.executeUpdate();
                }
                log.warn("V13: receipt counter {} moved from {} to {} (highest receipt already issued)", head, s[3], maxIssued);
            }
        }

        // 3. one counter row per branch prefix and year
        try (Statement st = c.createStatement()) {
            st.execute("ALTER TABLE receipt_sequence ADD CONSTRAINT uk_receipt_sequence_branch_year UNIQUE (branch_code, year)");
        }

        // 4. unique receipt numbers, if the existing data allows it
        List<String> duplicates = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT receipt_no, COUNT(*) FROM fee_submission WHERE receipt_no IS NOT NULL AND receipt_no <> '' "
                     + "GROUP BY receipt_no HAVING COUNT(*) > 1 ORDER BY receipt_no LIMIT 200")) {
            while (rs.next()) duplicates.add(rs.getString(1) + " x" + rs.getInt(2));
        }
        if (duplicates.isEmpty()) {
            try (Statement st = c.createStatement()) {
                st.execute("ALTER TABLE fee_submission ADD CONSTRAINT uk_fee_submission_receipt_no UNIQUE (receipt_no)");
            }
            log.info("V13: unique rule added on fee_submission.receipt_no");
        } else {
            log.warn("RECEIPT-DUPLICATES V13: {} receipt number(s) already used more than once - unique rule on "
                    + "fee_submission.receipt_no NOT added; new duplicates are still prevented by the locked counter. "
                    + "Clean up, then run the SQL in docs/deployment/receipt-numbers.md. First ones: {}", duplicates.size(), duplicates);
        }
    }
}
