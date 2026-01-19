// BlockchainCSP.java
// Lars-Ake Fredlund - MMXXIV

package cc.blockchain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;

import org.jcsp.lang.Alternative;
import org.jcsp.lang.AltingChannelInput;
import org.jcsp.lang.Any2OneChannel;
import org.jcsp.lang.CSProcess;
import org.jcsp.lang.Channel;
import org.jcsp.lang.Guard;
import org.jcsp.lang.One2OneChannel;
import org.jcsp.lang.ProcessManager;

// importar bibliotecas para estructuras de datos
import es.upm.aedlib.map.Map;
import es.upm.aedlib.map.HashTableMap;

// importar otras librerías

public class BlockchainCSP implements Blockchain, CSProcess {

	private Map<String, Integer> cuentas; // Mapa para almacenar las cuentas y sus saldos
	private Map<String, String> identidades; // Mapa para almacenar identificadores publicos y los privados asociados
	private Collection<PetTransferir> espPetTransf; // Coleccion para peticiones aplazadas de transferencia
	private Collection<PetAlertar> espPetAlertar; // Coleccion para peticiones aplazadas de alertas

	// peticiones aplazadas: un canal por operación
	private Any2OneChannel chCrear;
	private Any2OneChannel chDisponible;
	private Any2OneChannel chTransferir;
	private Any2OneChannel chAlertar; 

	// Cada peticion contiene los datos de la llamada a la operacion
	// y un canal 1:1 donde se deja esperando al cliente hasta que
	// la peticion pueda ser atendida (con la tecnica del Ack)

	public class PetCrear {
		String idPrivado;
		String idPublico;
		int saldo;
		One2OneChannel resp; // para tratamiento de excepciones

		public PetCrear(String idPrivado, String idPublico, int saldo) {
			this.idPrivado = idPrivado;
			this.idPublico = idPublico;
			this.saldo = saldo;
			this.resp = Channel.one2one();
		}
	}

	public class PetDisponible {
		String idPrivado; 
		One2OneChannel resp; // para tratamiento de excepciones 

		public PetDisponible(String idPrivado) {
			this.idPrivado = idPrivado;
			this.resp = Channel.one2one();
		}
	}

	// Transferir por peticiones aplazadas
	public class PetTransferir {
		String idPrivado;
		String idPublico;
		int saldo;
		One2OneChannel resp; // para tratamiento de excepciones 

		public PetTransferir(String idPrivado, String idPublico, int saldo) {
			this.idPrivado = idPrivado;
			this.idPublico = idPublico;
			this.saldo = saldo;
			this.resp = Channel.one2one();
		}
	}

	// Alertar por peticiones aplazadas
	public class PetAlertar {
		String idPrivado;
		int saldo;
		One2OneChannel resp; // para tratamiento de excepciones 

		public PetAlertar(String idPrivado, int saldo) {
			this.idPrivado = idPrivado;
			this.saldo = saldo;
			this.resp = Channel.one2one();
		} 
	}

	public BlockchainCSP () {
		cuentas = new HashTableMap<String, Integer>();
		identidades = new HashTableMap<String, String>();
		espPetTransf = new ArrayList<>(); 
		espPetAlertar = new ArrayList<>();
		// peticiones aplazadas: un canal por operación
		this.chCrear      = Channel.any2one();
		this.chAlertar    = Channel.any2one();
		this.chDisponible = Channel.any2one();
		this.chTransferir = Channel.any2one();
		// arrancamos el servidor al crear un nBlockchainCSP!
		new ProcessManager(this).start();
	}

	public void crear (String idPrivado, String idPublico, int saldo) {
		PetCrear p_c = new PetCrear(idPrivado, idPublico, saldo);
		chCrear.out().write(p_c);
		try {
			Object resp = p_c.resp.in().read();
			if(resp instanceof Exception) {
				throw (Exception) resp;
			}
		} catch (Exception e) {
			throw new IllegalArgumentException("Error al crear cuenta", e);
		}
	}


	public void transferir (String idPrivado, String idPublico, int v) {
		PetTransferir p_t = new PetTransferir(idPrivado, idPublico, v);
		chTransferir.out().write(p_t); // Mandar PetTransferir al servidor
		try{
			Object resp = p_t.resp.in().read();
			if(resp instanceof Exception) {
				throw (Exception) resp;
			}
		} catch (Exception e) {
			throw new IllegalArgumentException("Error en la transferencia", e);
		}
	}

	public int disponible (String idPrivado) {
		int saldo = -1;
		PetDisponible p_d = new PetDisponible(idPrivado);
		chDisponible.out().write(p_d);
		try {
			Object resp = p_d.resp.in().read();
			if(resp instanceof Exception) {
				throw (Exception) resp;
			} else {
				saldo = (int) resp;
			}
		} catch (Exception e) {
			throw new IllegalArgumentException("Error al comprobar disponibilidad", e);
		}
		return (int) saldo;
	}

	public void alertarMax(String idPrivado, int max) {
		PetAlertar p_a = new PetAlertar(idPrivado, max);
		chAlertar.out().write(p_a);
		try {
			Object resp = p_a.resp.in().read();
			if(resp instanceof Exception) {
				throw (Exception) resp;
			}
		} catch (Exception e) {
			throw new IllegalArgumentException("Error al crear alerta", e);
		}
	}

	// Código del servidor
	public void run() {
		final int CREAR      = 0;
		final int DISPONIBLE = 1;
		final int TRANSFERIR = 2;
		final int ALERTAR    = 3;

		final Guard[] guards = new AltingChannelInput[4];
		guards[CREAR]      = chCrear.in();
		guards[DISPONIBLE] = chDisponible.in();
		guards[TRANSFERIR] = chTransferir.in();
		guards[ALERTAR]    = chAlertar.in();
		Alternative servicios = new Alternative(guards);

		final int COND_CREAR = 0;
		final int COND_DISPONIBLE = 1;
		final int COND_TRANSFERIR = 2;
		final int COND_ALERTAR = 3;
		boolean[] sincCond = new boolean[4]; // Una por cada canal

		// Bucle principal del servicio
		while(true) {

			sincCond[COND_CREAR] = true;		// CPRE: true
			sincCond[COND_DISPONIBLE] = true; 	// CPRE: true
			sincCond[COND_TRANSFERIR] = true; 	// Peticion aplazada -> Se obliga a true ya que CPRE depende de param
			sincCond[COND_ALERTAR] = true; 		// Peticion aplazada -> Se obliga a true ya que CPRE depende de param

			int servicio = servicios.fairSelect(sincCond);

			switch (servicio) {
			case CREAR: // CPRE: Cierto

				PetCrear p_c = (PetCrear) chCrear.in().read(); // Leer la peticion de creacion de cuenta desde el canal de entrada
				// Precondiciones
				if(p_c.saldo < 0) {
					p_c.resp.out().write(new IllegalArgumentException("Saldo inicial menor que cero"));	
				}
				else if(identidades.containsKey(p_c.idPublico)) {
					p_c.resp.out().write(new IllegalArgumentException("idPublico ya existente"));
				}
				else if(cuentas.containsKey(p_c.idPrivado)) {
					p_c.resp.out().write(new IllegalArgumentException("idPrivado ya existente"));
				} else { 
					// Si se cumplen, agregamos la cuenta al mapa de identidades y cuentas
					identidades.put(p_c.idPublico, p_c.idPrivado);
					cuentas.put(p_c.idPrivado, p_c.saldo);
					p_c.resp.out().write("OK!"); // Escribir mensaje de exito en el canal de respuesta
				}

				break;
			case DISPONIBLE: // CPRE: Cierto

				PetDisponible p_d = (PetDisponible) chDisponible.in().read(); // Leer la peticion de creacion de cuenta desde el canal de entrada
				// Precondicion
				if(!cuentas.containsKey(p_d.idPrivado)) {
					p_d.resp.out().write(new IllegalArgumentException("Cuenta no encontrada!"));
				} else {
					// Se cumple
					int valor = cuentas.get(p_d.idPrivado);  // Obtención del saldo de la cuenta
					p_d.resp.out().write(valor); // Devolución del saldo
				}

				break;
			case TRANSFERIR: // CPRE aplazada

				boolean encontrado = false; // Flag para indicar si se encuentra una transferencia aplazada para la cuenta
				PetTransferir p_t = (PetTransferir) chTransferir.in().read(); // Leer la peticion de creacion de cuenta desde el canal de entrada
				// Precondiciones
				if (p_t.saldo <= 0) {
					p_t.resp.out().write(new IllegalArgumentException("Valor menor o igual a cero"));
				}
				else if (!identidades.containsKey(p_t.idPublico)) {
					p_t.resp.out().write(new IllegalArgumentException("Identificador de la cuenta destino no existe"));
				}
				else if (!cuentas.containsKey(p_t.idPrivado)) {
					p_t.resp.out().write(new IllegalArgumentException("Identificador de la cuenta origen no existe"));
				}
				else if (p_t.idPrivado.equals(identidades.get(p_t.idPublico))) {
					p_t.resp.out().write(new IllegalArgumentException("idPrivado e idPublico identifican la misma cuenta!"));
				} else {
					// Se cumplen las precondiciones
					// CPRE: Verificar si el saldo es insuficiente, comprobar si la cuenta con 
					// idPrivado se encuentra actualmente con alguna transferencia en espera y 
					// bloquear si es necesario

					Iterator<PetTransferir> itComprueba = espPetTransf.iterator();
					while(itComprueba.hasNext() && !encontrado) {
						PetTransferir pTransferencia = itComprueba.next();
						// Verificar si existe una transferencia aplazada para esta cuenta
						if(pTransferencia.idPrivado.equals(p_t.idPrivado)) encontrado = true; // Verifica si existe una transferencia aplazada para esta cuenta
					}
					// Si el saldo de la cuenta origen es insuficiente o hay una transferencia aplazada
					if (cuentas.get(p_t.idPrivado) < p_t.saldo || encontrado) {
						espPetTransf.add(p_t);
						// Bloquear la operacion
					} else { 
						// Actualizar el saldo de la cuenta origen
						cuentas.put(p_t.idPrivado, cuentas.get(p_t.idPrivado) - p_t.saldo);

						// Actualizar el saldo de la cuenta destino
						cuentas.put(identidades.get(p_t.idPublico), cuentas.get(identidades.get(p_t.idPublico)) + p_t.saldo);
						p_t.resp.out().write("OK!");
					}
				}
				break;
			case ALERTAR: // CPRE aplazada

				PetAlertar p_a = (PetAlertar) chAlertar.in().read(); // Leer la peticion de creacion de cuenta desde el canal de entrada
				/* PRE */
				if(!cuentas.containsKey(p_a.idPrivado)) {
					p_a.resp.out().write(new IllegalArgumentException("Cuenta con idPrivado no encontrada")); 
				} else if(p_a.saldo < 0) {
					p_a.resp.out().write(new IllegalArgumentException("Saldo menor que cero"));
				} else {
					// Se cumplen las precondiciones
					/* CPRE */
					int saldo = cuentas.get(p_a.idPrivado); // Obtencion del saldo actual de la cuenta
					if(saldo <= p_a.saldo) { // Si el saldo actual es menor o igual al umbral maximo, peticion aplazada
						espPetAlertar.add(p_a);
					} else {
						// Se escribe una alerta y un mensaje de exito en el canal de respuesta
						System.out.println("[ALERTA]: El saldo de la cuenta con id " + p_a.idPrivado + " es mayor a " + p_a.saldo + ".\n");
						p_a.resp.out().write("OK!");
					}
				}

				break;
			} // switch

			revisarPeticiones();

		} // bucle servidor
	} // run()

	// otros métodos auxiliares

	private void revisarPeticiones() {
		// Llamar a funcion de revision de peticiones aplazadoas
		//Peticiones aplazadas de transferencias
		boolean cambios;
		do {
			cambios = false;
			Collection<PetTransferir> peticionesAplazadasCopy = new ArrayList<>(espPetTransf);
			Iterator<PetTransferir> itPeticionesAplazadas = peticionesAplazadasCopy.iterator();
			// Strings para comparar claves y hacer respetar el orden FIFO
			String claveAnterior = "";
			String claveActual;
			while(itPeticionesAplazadas.hasNext()){
				PetTransferir peticionAplazada = itPeticionesAplazadas.next();
				claveActual = peticionAplazada.idPrivado;
				if(claveAnterior.equals(claveActual)) {
					claveAnterior = claveActual;
					continue;
					// Siguiente iteracion del while, salta el resto del codigo
				}
				// Vuelve a evaluar CPRE
				if (cuentas.get(claveActual) < peticionAplazada.saldo) {
					claveAnterior = claveActual;
					continue; // Sigue revisando otras peticiones aplazadas
				}
				cuentas.put(claveActual, (cuentas.get(claveActual) - peticionAplazada.saldo));
				cuentas.put(identidades.get(peticionAplazada.idPublico), (cuentas.get(identidades.get(peticionAplazada.idPublico)) + peticionAplazada.saldo));
				espPetTransf.remove(peticionAplazada);
				cambios = true;
				peticionAplazada.resp.out().write("OK!"); // Responder a la petición de transferencia
			}
		} while (cambios);

		// Peticiones aplazadas de alertas
		Iterator<PetAlertar> it = espPetAlertar.iterator();
		while (it.hasNext()) {
			PetAlertar p = it.next();
			if (cuentas.containsKey(p.idPrivado) && cuentas.get(p.idPrivado) > p.saldo) { // Si la petición pertenece a la cuenta actual y su saldo es mayor al umbral
				it.remove();
				System.out.println("[ALERTA]: El saldo de la cuenta con id " + p.idPrivado + " es mayor a " + p.saldo + ".\n");
				p.resp.out().write("OK!"); // Responder a la petición de alerta
			}
		}

	}


}
