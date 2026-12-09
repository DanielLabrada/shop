package view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

import main.Shop;
import model.Product;
import model.Amount;
import utils.Constants;

public class ProductView extends JDialog implements ActionListener{

	private static final long serialVersionUID = 1L;
	private Shop shop;
	private int option;
	private JButton okButton;
	private JButton cancelButton;
	private JTextField textFieldName;
	private JTextField textFieldStock;
	private JTextField textFieldPrice;
	private final JPanel contentPanel = new JPanel();

	/**
	 * Launch the application.
	 */
	

	/**
	 * Create the dialog.
	 */
	public ProductView(Shop shop, int option) {
		this.shop = shop;
		this.option = option;
		
		// main configuration dialog
		switch (option) {
		case Constants.OPTION_ADD_PRODUCT:
			setTitle("Añadir Producto");			
			break;
		case Constants.OPTION_ADD_STOCK:
			setTitle("Actualizar Stock");
			break;
		case Constants.OPTION_REMOVE_PRODUCT:
			setTitle("Eliminar Producto");			
			break;		

		default:
			break;
		}
		setBounds(100, 100, 450, 300);
		getContentPane().setLayout(new BorderLayout());
		contentPanel.setBorder(new EmptyBorder(5, 5, 5, 5));
		getContentPane().add(contentPanel, BorderLayout.CENTER);
		contentPanel.setLayout(null);
		
		// name section
		JLabel lblName = new JLabel(option == Constants.OPTION_REMOVE_PRODUCT ? "ID producto:" : "Nombre producto:");
		lblName.setFont(new Font("Tahoma", Font.PLAIN, 15));
		lblName.setBounds(33, 10, 119, 19);
		contentPanel.add(lblName);
		textFieldName = new JTextField();
		textFieldName.setHorizontalAlignment(SwingConstants.RIGHT);
		textFieldName.setFont(new Font("Tahoma", Font.PLAIN, 15));
		textFieldName.setBounds(169, 10, 136, 25);
		contentPanel.add(textFieldName);
		textFieldName.setColumns(10);		
		
		// stock section
		JLabel lblStock = new JLabel(option == Constants.OPTION_ADD_STOCK ? "Stock final:" : "Stock producto:");
		lblStock.setFont(new Font("Tahoma", Font.PLAIN, 15));
		lblStock.setBounds(33, 50, 119, 19);
		contentPanel.add(lblStock);
		textFieldStock = new JTextField();
		textFieldStock.setHorizontalAlignment(SwingConstants.RIGHT);
		textFieldStock.setFont(new Font("Tahoma", Font.PLAIN, 15));
		textFieldStock.setBounds(169, 50, 136, 25);
		contentPanel.add(textFieldStock);
		textFieldStock.setColumns(10);
		if (option == Constants.OPTION_ADD_PRODUCT || option == Constants.OPTION_ADD_STOCK) {
			lblStock.setVisible(true);
			textFieldStock.setVisible(true);			
		}else {
			lblStock.setVisible(false);
			textFieldStock.setVisible(false);
		}
		
		// price section
		JLabel lblPrice = new JLabel("Precio mayorista:");
		lblPrice.setFont(new Font("Tahoma", Font.PLAIN, 15));
		lblPrice.setBounds(33, 90, 119, 19);
		contentPanel.add(lblPrice);
		textFieldPrice = new JTextField();
		textFieldPrice.setHorizontalAlignment(SwingConstants.RIGHT);
		textFieldPrice.setFont(new Font("Tahoma", Font.PLAIN, 15));
		textFieldPrice.setBounds(169, 90, 136, 25);
		contentPanel.add(textFieldPrice);
		textFieldPrice.setColumns(10);
		if (option == Constants.OPTION_ADD_PRODUCT) {
			lblPrice.setVisible(true);
			textFieldPrice.setVisible(true);			
		}else {
			lblPrice.setVisible(false);
			textFieldPrice.setVisible(false);
		}
		
		
		{
			JPanel buttonPane = new JPanel();
			buttonPane.setLayout(new FlowLayout(FlowLayout.RIGHT));
			getContentPane().add(buttonPane, BorderLayout.SOUTH);
			{
				okButton = new JButton("OK");
				okButton.setActionCommand("OK");
				buttonPane.add(okButton);
				getRootPane().setDefaultButton(okButton);
				okButton.addActionListener(this);
			}
			{
				cancelButton = new JButton("Cancel");
				cancelButton.setActionCommand("Cancel");
				buttonPane.add(cancelButton);
				cancelButton.addActionListener(this);
			}
		}
	}

	@Override
	public void actionPerformed(ActionEvent e) {
		if (e.getSource() == okButton) {
			String name = textFieldName.getText().trim();
			if (name.isEmpty()) {
				showError(option == Constants.OPTION_REMOVE_PRODUCT
						? "El ID del producto es obligatorio."
						: "El nombre del producto es obligatorio.");
				return;
			}

			Product product;
			try {
				switch (this.option) {
				case Constants.OPTION_ADD_PRODUCT:
					if (shop.findProduct(name) != null) {
						showError("El producto ya existe.");
						return;
					}
					double price = Double.parseDouble(textFieldPrice.getText().trim().replace(',', '.'));
					int stock = Integer.parseInt(textFieldStock.getText().trim());
					if (!Double.isFinite(price) || price <= 0 || stock < 0) {
						showError("El precio debe ser mayor que cero y el stock no puede ser negativo.");
						return;
					}
					product = new Product(name, new Amount(price), true, stock);
					if (!shop.addProduct(product)) {
						showError("No se pudo guardar el producto en el inventario. Comprueba la conexión y la estructura de la base de datos.");
						return;
					}
					JOptionPane.showMessageDialog(this, "Producto añadido.", "Información",
							JOptionPane.INFORMATION_MESSAGE);
					dispose();
					break;

				case Constants.OPTION_ADD_STOCK:
					product = shop.findProduct(name);
					if (product == null) {
						showError("El producto no existe.");
						return;
					}
					int newStock = Integer.parseInt(textFieldStock.getText().trim());
					if (newStock < 0) {
						showError("El stock no puede ser negativo.");
						return;
					}
					int previousStock = product.getStock();
					product.setStock(newStock);
					if (!shop.updateProduct(product)) {
						product.setStock(previousStock);
						showError("No se pudo actualizar el stock en la base de datos.");
						return;
					}
					JOptionPane.showMessageDialog(this, "Stock actualizado a " + newStock + ".", "Información",
							JOptionPane.INFORMATION_MESSAGE);
					dispose();
					break;

				case Constants.OPTION_REMOVE_PRODUCT:
					int productId = Integer.parseInt(name);
					if (productId <= 0) {
						showError("El ID del producto debe ser un entero positivo.");
						return;
					}
					if (!shop.deleteProduct(productId)) {
						showError("No se encontró el producto con ese ID o no se pudo eliminar.");
						return;
					}
					JOptionPane.showMessageDialog(this, "Producto eliminado.", "Información",
							JOptionPane.INFORMATION_MESSAGE);
					dispose();
					break;
				default:
					break;
				}
			} catch (NumberFormatException ex) {
				showError("Revisa los números introducidos: precio, stock o ID no válidos.");
			}
		}

		if (e.getSource() == cancelButton) {
			dispose();
		}
	}

	private void showError(String message) {
		JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
	}

}
