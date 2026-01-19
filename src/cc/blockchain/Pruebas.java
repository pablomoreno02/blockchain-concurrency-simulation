package cc.blockchain;

public class Pruebas {
	public static void main(String[] args) {
		Blockchain blockchain;
		blockchain = new BlockchainCSP();

		blockchain.crear("priv1", "pub1", 100);
		blockchain.crear("priv2", "pub2", 200);
		blockchain.crear("priv3", "pub3", 300);

		System.out.println(blockchain.disponible("priv1"));
		System.out.println(blockchain.disponible("priv2"));
		System.out.println(blockchain.disponible("priv3"));

		// Thread 1
		Thread makeTransfersThread = new Thread(() -> {
			try {
				blockchain.transferir("priv1", "pub2", 150);
			} catch (Exception e) {
				e.printStackTrace();
			}
		});

		// Thread 2
		Thread makeTransfersThread2 = new Thread(() -> {
			try {
				Thread.sleep(50); // Forzamos a que se ejecute antes el otro Thread
				blockchain.transferir("priv3", "pub1", 150);
			} catch (Exception e) {
				e.printStackTrace();
			}
		});

		// Thread 3
		Thread makeTransfersThread3 = new Thread(() -> {
			try {
				Thread.sleep(10); // Forzamos a que se ejecute antes el otro Thread
				blockchain.transferir("priv2", "pub3", 350);
			} catch (Exception e) {
				e.printStackTrace();
			}
		});

		// Thread 4
		Thread makeTransfersThread4 = new Thread(() -> {
			try {
				blockchain.alertarMax("priv1", 245);
			} catch (Exception e) {
				e.printStackTrace();
			}
		});

		// Thread 5
		Thread makeTransfersThread5 = new Thread(() -> {
			try {
				Thread.sleep(5);
				blockchain.transferir("priv1", "pub2", 20);
			} catch (Exception e) {
				e.printStackTrace();
			}
		});

		makeTransfersThread4.start();
		makeTransfersThread.start();
		makeTransfersThread2.start();
		makeTransfersThread3.start();
		makeTransfersThread5.start();


		try {
			makeTransfersThread4.join();
			makeTransfersThread.join();
			makeTransfersThread2.join();
			makeTransfersThread3.join();
			makeTransfersThread5.join();

		} catch (InterruptedException e) {
			e.printStackTrace();
		}

		System.out.println(blockchain.disponible("priv1"));
		System.out.println(blockchain.disponible("priv2"));
		System.out.println(blockchain.disponible("priv3"));
	}
}
