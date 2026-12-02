package client.network;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class SendMessageThread extends Thread {
	private PrintWriter pw;
	private Socket socket;
	private BufferedReader reader;
	private volatile boolean spectator = false;
	
	//Room 입장 후 처음 대기 상태
	private volatile String phase = "WAITING";
	
	//======관전자 모드======
	public void setSpectator(boolean spectator) {
	    this.spectator = spectator;
	}

	// 게임이 끝나면 잠금 풀기 (다시하기 1/2는 입력해야 하니까)
	public void setPhase(String phase) {
	    this.phase = phase;
	    if (phase.equals("RESULT") || phase.equals("WAITING")) {
	        spectator = false;
	    }
	}
	//====================
	
	//메세지를 보낼 준비
	public SendMessageThread(Socket socket) {
		this.socket = socket;
		try {
			reader = new BufferedReader(
					new InputStreamReader(System.in,StandardCharsets.UTF_8));
			pw = new PrintWriter(
					new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8),true);
		} catch(IOException e) {
			e.printStackTrace();
		}
	}
	
	//메세지 입력 받기
	public void sendMessage() throws IOException{
		String message = reader.readLine();
		if (spectator) {
		    System.out.println("[관전 중] 게임이 끝날 때까지 입력할 수 없습니다.");
		    return;   // 서버로 안 보냄
		}
		if(message == null) {
			interrupt();
			return;
		}
		
		
		String currentPhase = phase;
		String request = "";
		
		//메시지 구분
		if (currentPhase.equals("CHATTING")) {
			request = "CHAT:"+message;
		} else if(currentPhase.equals("VOTING")) {
			request = "VOTE:" + message;
		} else if(currentPhase.equals("LIAR_GUESSING")) {
			request = "GUESS:" + message;
		} else {
			request = message;
		}
		
		//서버에 메세지 보내기
		pw.println(request);
	}

	@Override
	public void run() {
		// TODO Auto-generated method stub
		
		//메세지 계속 입력받기
		while(!Thread.currentThread().isInterrupted()) {
			try {
				sendMessage();
			}catch(IOException e) {
				System.out.println("서버로 메세지 전송 중 오류 발생: "+ e.getMessage());
				break;
			}
		}
	}
	
	
}
