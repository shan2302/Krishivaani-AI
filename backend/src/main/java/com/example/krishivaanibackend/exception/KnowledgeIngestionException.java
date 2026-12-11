package com.example.krishivaanibackend.exception;

public class KnowledgeIngestionException extends RuntimeException{
    public KnowledgeIngestionException(String message){
        super(message);
    }

    public KnowledgeIngestionException(String message, Throwable cause){
        super(message,cause);
    }

}
