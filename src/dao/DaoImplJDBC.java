package dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import model.Amount;
import model.Employee;
import model.Product;

public class DaoImplJDBC implements Dao {
	private Connection connection;

	@Override
	public void connect() {
		String url = "jdbc:mysql://localhost:3306/shop";
		String user = "root";
		String pass = "";
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
			this.connection = DriverManager.getConnection(url, user, pass);
		} catch (ClassNotFoundException | SQLException e) {
			e.printStackTrace();
		}
	}

	@Override
	public void disconnect() {
		if (connection != null) {
			try {
				connection.close();
			} catch (SQLException e) {
				e.printStackTrace();
			}
			connection = null;
		}
	}

	private void ensureConnection() {
		if (connection == null) {
			connect();
			return;
		}
		try {
			if (connection.isClosed()) {
				connect();
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	private boolean ensureInventoryTable() {
		ensureConnection();
		if (connection == null) {
			return false;
		}
		String sql = "CREATE TABLE IF NOT EXISTS inventory ("
				+ "id INT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
				+ "name VARCHAR(255) NOT NULL, "
				+ "public_price DOUBLE, "
				+ "wholesaler_price DOUBLE, "
				+ "available BOOLEAN DEFAULT TRUE, "
				+ "stock INT NOT NULL DEFAULT 0)";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
			return false;
		}
		boolean hasId;
		try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM inventory WHERE 1 = 0");
				ResultSet columns = ps.executeQuery()) {
			hasId = findColumn(columns, "id", "product_id") != null;
		} catch (SQLException e) {
			e.printStackTrace();
			return false;
		}
		if (!hasId) {
			try (Statement alter = connection.createStatement()) {
				alter.executeUpdate("ALTER TABLE inventory ADD COLUMN id INT NOT NULL AUTO_INCREMENT UNIQUE FIRST");
			} catch (SQLException e) {
				e.printStackTrace();
				return false;
			}
		}
		return true;
	}

	private void ensureHistoricalInventoryTable() {
		ensureConnection();
		String sql = "CREATE TABLE IF NOT EXISTS historical_inventory ("
				+ "id INT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
				+ "name VARCHAR(255) NOT NULL, "
				+ "public_price DOUBLE, "
				+ "wholesaler_price DOUBLE, "
				+ "available BOOLEAN DEFAULT TRUE, "
				+ "stock INT NOT NULL DEFAULT 0, "
				+ "exported_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	private String normalizeColumn(String original) {
		if (original == null) {
			return "";
		}
		return original.toLowerCase(Locale.ROOT).replace(" ", "_").replace("-", "_");
	}

	private String resolveColumn(ResultSet rs, String... candidates) throws SQLException {
		String column = findColumn(rs, candidates);
		if (column != null) {
			return column;
		}
		throw new SQLException("No se encontró ninguna columna compatible: " + String.join(", ", candidates));
	}

	private String findColumn(ResultSet rs, String... candidates) throws SQLException {
		ResultSetMetaData metaData = rs.getMetaData();
		Set<String> accepted = new HashSet<>();
		for (String candidate : candidates) {
			accepted.add(normalizeColumn(candidate));
		}
		for (int i = 1; i <= metaData.getColumnCount(); i++) {
			String columnName = normalizeColumn(metaData.getColumnLabel(i));
			if (accepted.contains(columnName)) {
				return metaData.getColumnLabel(i);
			}
		}
		return null;
	}

	private int readInt(ResultSet rs, String... candidates) throws SQLException {
		String column = resolveColumn(rs, candidates);
		return rs.getInt(column);
	}

	private double readDouble(ResultSet rs, String... candidates) throws SQLException {
		String column = resolveColumn(rs, candidates);
		return rs.getDouble(column);
	}

	private boolean readBoolean(ResultSet rs, String... candidates) throws SQLException {
		String column = resolveColumn(rs, candidates);
		return rs.getBoolean(column);
	}

	private String readString(ResultSet rs, String... candidates) throws SQLException {
		String column = resolveColumn(rs, candidates);
		return rs.getString(column);
	}

	private Product mapProduct(ResultSet rs) throws SQLException {
		String idColumn = findColumn(rs, "id", "product_id");
		String name = readString(rs, "name", "product_name");
		double wholesalerPrice = readDouble(rs, "wholesaler_price", "wholesalerPrice", "cost_price", "wholesale_price");
		String publicPriceColumn = findColumn(rs, "public_price", "publicPrice", "price");
		double publicPrice = publicPriceColumn == null ? wholesalerPrice * 2 : rs.getDouble(publicPriceColumn);
		boolean available = readBoolean(rs, "available", "is_available", "active");
		int stock = readInt(rs, "stock");

		Product product = new Product(name, new Amount(wholesalerPrice), available, stock);
		if (idColumn != null) {
			product.setId(rs.getInt(idColumn));
		}
		product.setPublicPrice(new Amount(publicPrice));
		return product;
	}

	@Override
	public Employee getEmployee(int employeeId, String password) {
		Employee employee = null;
		ensureConnection();
		String query = "SELECT * FROM employee WHERE employeeId = ? AND password = ?";
		try (PreparedStatement ps = connection.prepareStatement(query)) {
			ps.setInt(1, employeeId);
			ps.setString(2, password);
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) {
					employee = new Employee(rs.getInt("employeeId"), rs.getString("name"), rs.getString("password"));
				}
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
		return employee;
	}

	@Override
	public boolean addProduct(Product product) {
		if (product == null) {
			return false;
		}
		ensureConnection();
		if (connection == null || !ensureInventoryTable()) {
			return false;
		}
		try (PreparedStatement columnsQuery = connection.prepareStatement("SELECT * FROM inventory WHERE 1 = 0");
				ResultSet columns = columnsQuery.executeQuery()) {
			ArrayList<String> names = new ArrayList<>();
			ArrayList<Object> values = new ArrayList<>();
			addInsertValue(columns, names, values, product.getName(), true, "name", "product_name");
			addInsertValue(columns, names, values, product.getPublicPrice().getValue(), false,
					"public_price", "publicPrice", "price");
			addInsertValue(columns, names, values, product.getWholesalerPrice().getValue(), false,
					"wholesaler_price", "wholesalerPrice", "cost_price", "wholesale_price");
			addInsertValue(columns, names, values, product.isAvailable(), false, "available", "is_available", "active");
			addInsertValue(columns, names, values, product.getStock(), true, "stock");

			StringBuilder sql = new StringBuilder("INSERT INTO inventory (");
			for (int i = 0; i < names.size(); i++) {
				if (i > 0) {
					sql.append(", ");
				}
				sql.append('`').append(names.get(i).replace("`", "``")).append('`');
			}
			sql.append(") VALUES (");
			for (int i = 0; i < names.size(); i++) {
				if (i > 0) {
					sql.append(", ");
				}
				sql.append('?');
			}
			sql.append(')');

			try (PreparedStatement ps = connection.prepareStatement(sql.toString(), Statement.RETURN_GENERATED_KEYS)) {
				for (int i = 0; i < values.size(); i++) {
					ps.setObject(i + 1, values.get(i));
				}
				if (ps.executeUpdate() != 1) {
					return false;
				}
				try (ResultSet keys = ps.getGeneratedKeys()) {
					if (keys.next()) {
						product.setId(keys.getInt(1));
					}
				}
				return true;
			}
		} catch (SQLException e) {
			e.printStackTrace();
			return false;
		}
	}

	private void addInsertValue(ResultSet columns, ArrayList<String> names, ArrayList<Object> values,
			Object value, boolean required, String... candidates) throws SQLException {
		String column = findColumn(columns, candidates);
		if (column == null) {
			if (required) {
				throw new SQLException("No se encontró ninguna columna compatible: " + String.join(", ", candidates));
			}
			return;
		}
		if (!names.contains(column)) {
			names.add(column);
			values.add(value);
		}
	}

	@Override
	public boolean updateProduct(Product product) {
		if (product == null) {
			return false;
		}
		ensureConnection();
		if (connection == null || !ensureInventoryTable()) {
			return false;
		}
		try (PreparedStatement columnsQuery = connection.prepareStatement("SELECT * FROM inventory WHERE 1 = 0");
				ResultSet columns = columnsQuery.executeQuery()) {
			String idColumn = resolveColumn(columns, "id", "product_id");
			ArrayList<String> names = new ArrayList<>();
			ArrayList<Object> values = new ArrayList<>();
			addInsertValue(columns, names, values, product.getName(), true, "name", "product_name");
			addInsertValue(columns, names, values, product.getPublicPrice().getValue(), false,
					"public_price", "publicPrice", "price");
			addInsertValue(columns, names, values, product.getWholesalerPrice().getValue(), false,
					"wholesaler_price", "wholesalerPrice", "cost_price", "wholesale_price");
			addInsertValue(columns, names, values, product.isAvailable(), false, "available", "is_available", "active");
			addInsertValue(columns, names, values, product.getStock(), true, "stock");

			StringBuilder sql = new StringBuilder("UPDATE inventory SET ");
			for (int i = 0; i < names.size(); i++) {
				if (i > 0) {
					sql.append(", ");
				}
				sql.append('`').append(names.get(i).replace("`", "``")).append("` = ?");
			}
			sql.append(" WHERE `").append(idColumn.replace("`", "``")).append("` = ?");

			try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
				for (int i = 0; i < values.size(); i++) {
					ps.setObject(i + 1, values.get(i));
				}
				ps.setInt(values.size() + 1, product.getId());
				return ps.executeUpdate() == 1;
			}
		} catch (SQLException e) {
			e.printStackTrace();
			return false;
		}
	}

	@Override
	public boolean deleteProduct(int productId) {
		if (productId <= 0) {
			return false;
		}
		ensureConnection();
		if (connection == null || !ensureInventoryTable()) {
			return false;
		}
		try (PreparedStatement columnsQuery = connection.prepareStatement("SELECT * FROM inventory WHERE 1 = 0");
				ResultSet columns = columnsQuery.executeQuery()) {
			String idColumn = resolveColumn(columns, "id", "product_id");
			String sql = "DELETE FROM inventory WHERE `" + idColumn.replace("`", "``") + "` = ?";
			try (PreparedStatement ps = connection.prepareStatement(sql)) {
				ps.setInt(1, productId);
				return ps.executeUpdate() == 1;
			}
		} catch (SQLException e) {
			e.printStackTrace();
			return false;
		}
	}

	@Override
	public ArrayList<Product> getInventory() {
		ArrayList<Product> inventory = new ArrayList<>();
		ensureConnection();
		ensureInventoryTable();
		String query = "SELECT * FROM inventory";
		try (PreparedStatement ps = connection.prepareStatement(query);
				ResultSet rs = ps.executeQuery()) {
			while (rs.next()) {
				inventory.add(mapProduct(rs));
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
		return inventory;
	}

	@Override
	public boolean writeInventory(ArrayList<Product> products) {
		if (products == null) {
			return false;
		}
		ensureConnection();
		if (connection == null) {
			return false;
		}
		ensureHistoricalInventoryTable();
		String deleteSql = "DELETE FROM historical_inventory";
		String insertSql = "INSERT INTO historical_inventory (name, public_price, wholesaler_price, available, stock) VALUES (?, ?, ?, ?, ?)";
		boolean originalAutoCommit = true;
		try {
			originalAutoCommit = connection.getAutoCommit();
			connection.setAutoCommit(false);
			try (PreparedStatement delete = connection.prepareStatement(deleteSql);
					PreparedStatement insert = connection.prepareStatement(insertSql)) {
				delete.executeUpdate();
				for (Product product : products) {
					if (product == null) {
						continue;
					}
					insert.setString(1, product.getName());
					insert.setDouble(2, product.getPublicPrice().getValue());
					insert.setDouble(3, product.getWholesalerPrice().getValue());
					insert.setBoolean(4, product.isAvailable());
					insert.setInt(5, product.getStock());
					insert.addBatch();
				}
				insert.executeBatch();
			}
			connection.commit();
			return true;
		} catch (SQLException e) {
			try {
				connection.rollback();
			} catch (SQLException rollbackError) {
				e.addSuppressed(rollbackError);
			}
			e.printStackTrace();
			return false;
		} finally {
			try {
				connection.setAutoCommit(originalAutoCommit);
			} catch (SQLException e) {
				e.printStackTrace();
			}
		}
	}
}
